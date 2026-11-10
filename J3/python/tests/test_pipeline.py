"""Pipeline de mise à jour sur API simulées (EF-D1 à D5, ENF-02, 03, 09)."""
import sqlite3
from contextlib import closing
from datetime import date

import pytest

from energyrisk import pipeline, variations
from energyrisk.catalogue import SERIES
from energyrisk.erreurs import ErreurMetier
from energyrisk.sources import http
from tests.api_simulee import ApiSimulee, donnees_par_defaut

pytestmark = pytest.mark.integration

CLES = {"FRED": "cle-fred-secrete", "EIA": "cle-eia-secrete"}
AUJOURD_HUI = date(2026, 10, 31)


@pytest.fixture
def api(monkeypatch):
    simulee = ApiSimulee()
    monkeypatch.setattr(http, "ouvrir", simulee)
    monkeypatch.setattr(http, "attendre", lambda secondes: None)
    return simulee


@pytest.fixture
def chemin(tmp_path):
    return tmp_path / "data" / "energyrisk.db"


def lancer(chemin):
    return pipeline.mettre_a_jour(chemin, AUJOURD_HUI, CLES)


def requete(chemin, sql, *parametres):
    with closing(sqlite3.connect(chemin)) as connexion:
        return connexion.execute(sql, parametres).fetchall()


def compte(chemin, table):
    return requete(chemin, f"SELECT COUNT(*) FROM {table}")[0][0]


def par_code(resume):
    return {serie["code"]: serie for serie in resume["series"]}


def test_premiere_mise_a_jour_charge_les_17_series(api, chemin):
    resume = par_code(lancer(chemin))

    assert len(resume) == 17 + 4 and all(s["statut"] == "OK" for s in resume.values())   # et 4 prolongements Yahoo
    assert compte(chemin, "serie") == 17
    assert resume["CL"]["dernier"] == "2020-06-30"
    codes_variations = {c for (c,) in requete(chemin, "SELECT DISTINCT code FROM variation")}
    assert codes_variations == {"WTI", "BRENT", "ESSENCE", "FIOUL", "KEROSENE", "DIESEL_LA", "PROPANE", "GAZ",
                                "DIESEL_NY", "CL", "HO", "RB", "NG"}
    assert compte(chemin, "journal") == 17 + 4


def test_catalogue_des_instruments(api, chemin):
    lancer(chemin)
    contrats = requete(chemin, "SELECT code, taille, valorisation FROM serie "
                               "WHERE role = 'contrat' AND code = famille ORDER BY code")
    assert contrats == [("CL", 1000.0, "WTI"), ("HO", 42000.0, "DIESEL_NY"),
                        ("NG", 10000.0, "GAZ"), ("RB", 42000.0, "ESSENCE")]
    assert requete(chemin, "SELECT COUNT(*) FROM serie WHERE role = 'produit'")[0][0] == 8


def test_anomalies_comptees_et_prix_negatif_conserve(api, chemin):
    wti = par_code(lancer(chemin))["WTI"]

    assert wti["ecartees"] == 2   # la valeur manquante du 10 mars et le prix négatif du 20 avril
    assert requete(chemin, "SELECT valeur FROM prix WHERE code = 'WTI' AND date = '2020-04-20'") == [(-36.98,)]
    assert requete(chemin, "SELECT COUNT(*) FROM prix WHERE code = 'WTI' AND date = '2020-03-10'") == [(0,)]
    assert requete(chemin, "SELECT COUNT(*) FROM variation WHERE code = 'WTI' AND date = '2020-04-20'") == [(0,)]
    assert requete(chemin, "SELECT COUNT(*) FROM variation WHERE code = 'WTI' AND date = '2020-04-21' "
                           "AND frequence = 'QUOTIDIENNE'") == [(1,)]


def test_seconde_mise_a_jour_n_ajoute_rien(api, chemin):
    lancer(chemin)
    prix, variations = compte(chemin, "prix"), requete(chemin, "SELECT * FROM variation ORDER BY 1, 2, 3")

    resume = lancer(chemin)

    assert all(s["ajoutees"] == 0 for s in resume["series"])
    assert compte(chemin, "prix") == prix
    assert requete(chemin, "SELECT * FROM variation ORDER BY 1, 2, 3") == variations


def test_mise_a_jour_incrementale(api, chemin):
    complet = donnees_par_defaut(fin=date(2020, 7, 31))
    api.donnees = {k: [(j, val) for j, val in lignes if j <= date(2020, 6, 30)] for k, lignes in complet.items()}
    lancer(chemin)
    api.donnees, api.adresses = complet, []

    resume = par_code(lancer(chemin))

    assert resume["WTI"]["ajoutees"] == 23 and resume["WTI"]["dernier"] == "2020-07-31"
    assert any("observation_start=2020-07-01" in a for a in api.adresses)
    assert any("start=2020-07-01" in a and "eia.gov" in a for a in api.adresses)


def test_serie_corrompue_ignoree_les_autres_mises_a_jour(api, chemin):
    api.corrompues = {"DHHNGSP", "RNGC2"}

    resume = par_code(lancer(chemin))

    assert resume["GAZ"]["statut"] == "ERREUR" and resume["NG2"]["statut"] == "ERREUR"
    assert resume["WTI"]["statut"] == "OK"
    assert requete(chemin, "SELECT COUNT(*) FROM prix WHERE code = 'GAZ'") == [(0,)]
    assert requete(chemin, "SELECT statut FROM journal WHERE code = 'GAZ'") == [("ERREUR",)]


def test_panne_reseau_base_inchangee(api, chemin):
    lancer(chemin)
    prix = compte(chemin, "prix")
    api.panne = True

    with pytest.raises(ErreurMetier) as erreur:
        lancer(chemin)

    assert erreur.value.code == "RESEAU"
    assert len(api.adresses) == 17 + 4 + http.ESSAIS   # premier passage, puis 3 essais sur la 1re série
    assert compte(chemin, "prix") == prix
    assert requete(chemin, "SELECT statut FROM journal ORDER BY id DESC LIMIT 1") == [("ERREUR",)]


def test_cle_refusee_arrete_tout(api, chemin):
    api.cle_refusee = True
    with pytest.raises(ErreurMetier) as erreur:
        lancer(chemin)
    assert erreur.value.code == "CLE_INVALIDE"
    assert compte(chemin, "prix") == 0


def test_cle_absente(monkeypatch, chemin):
    monkeypatch.delenv("FRED_API_KEY", raising=False)
    monkeypatch.setenv("EIA_API_KEY", "x")
    with pytest.raises(ErreurMetier) as erreur:
        pipeline.mettre_a_jour(chemin, AUJOURD_HUI)
    assert erreur.value.code == "CLE_ABSENTE" and "FRED_API_KEY" in str(erreur.value)


def test_cles_jamais_dans_la_base(api, chemin):
    api.corrompues = {"DCOILWTICO"}
    lancer(chemin)
    api.panne = True
    with pytest.raises(ErreurMetier):
        lancer(chemin)
    contenu = repr(requete(chemin, "SELECT * FROM journal"))
    assert "secrete" not in contenu


def test_pagination_eia(api, chemin, monkeypatch):
    from energyrisk.sources import eia
    monkeypatch.setattr(eia, "LONGUEUR", 40)
    resume = par_code(lancer(chemin))
    assert resume["CL"]["ajoutees"] == len(donnees_par_defaut()["RCLC1"])


# ----------------------------------------------------------------------------- prolongement par Yahoo

FIN_EIA = date(2020, 3, 31)


def eia_arretee(donnees):
    """L'EIA s'arrête au 31 mars 2020 ; FRED et Yahoo continuent jusqu'au 30 juin."""
    identifiants_eia = {s.identifiant for s in SERIES if s.source == "EIA"}
    return {k: [(j, v) for j, v in lignes if k not in identifiants_eia or j <= FIN_EIA] for k, lignes in donnees.items()}


def requete_prix(chemin, code):
    with closing(sqlite3.connect(chemin)) as connexion:
        return [(date.fromisoformat(j), v) for j, v in connexion.execute(
            "SELECT date, valeur FROM prix WHERE code = ? UNION SELECT date, valeur FROM prix_yahoo WHERE code = ? ORDER BY 1",
            (code, code))]


def test_yahoo_prolonge_les_contrats_apres_l_eia_sans_toucher_aux_prix_officiels(api, chemin):
    api.donnees = eia_arretee(donnees_par_defaut())

    resume = par_code(lancer(chemin))

    assert resume["CL"]["dernier"] == "2020-03-31" and resume["CL (Yahoo)"]["dernier"] == "2020-06-30"
    assert resume["CL (Yahoo)"]["statut"] == "OK" and resume["CL (Yahoo)"]["source"] == "Yahoo"
    assert requete(chemin, "SELECT MAX(date) FROM prix WHERE code = 'CL'") == [("2020-03-31",)]
    assert requete(chemin, "SELECT MIN(date), MAX(date) FROM prix_yahoo WHERE code = 'CL'") == [("2020-04-01", "2020-06-30")]
    assert requete(chemin, "SELECT MAX(date) FROM variation WHERE code = 'CL' AND frequence = 'QUOTIDIENNE'") == [("2020-06-30",)]
    message = requete(chemin, "SELECT message FROM journal WHERE code = 'CL (Yahoo)'")[0][0]
    assert "Écart médian avec l'EIA" in message and "0,000 %" in message
    assert requete(chemin, "SELECT MAX(date) FROM prix WHERE code = 'CL2'") == [("2020-03-31",)]


def test_yahoo_lendemain_d_echeance_ecarte_les_autres_jours_gardes(api, chemin):
    api.donnees = eia_arretee(donnees_par_defaut())

    resume = par_code(lancer(chemin))

    jours = [j for j, _ in requete_prix(chemin, "CL")]
    lendemains = [jours[jours.index(fin) + 1] for fin in variations.echeances("CL", jours)
                  if fin >= FIN_EIA and jours.index(fin) + 1 < len(jours)]
    assert lendemains and resume["CL (Yahoo)"]["ecartees"] == len(lendemains)
    dates = {j for (j,) in requete(chemin, "SELECT date FROM variation WHERE code = 'CL' AND frequence = 'QUOTIDIENNE'")}
    assert all(j.isoformat() not in dates for j in lendemains)
    semaines = dict(requete(chemin, "SELECT date, echeance FROM variation WHERE code = 'CL' AND frequence = 'HEBDOMADAIRE'"))
    assert all(semaines[variations.vendredi(j).isoformat()] == 1 for j in lendemains)   # complétées par le spot
    assert "lendemain(s) d'échéance" in requete(chemin, "SELECT message FROM journal WHERE code = 'CL (Yahoo)'")[0][0]
    assert resume["CL"]["ecartees"] == 0                         # rien d'imputé à l'EIA


def test_yahoo_ne_change_aucune_variation_officielle(api, chemin, tmp_path):
    api.donnees = eia_arretee(donnees_par_defaut())
    lancer(chemin)
    avec = requete(chemin, "SELECT * FROM variation WHERE code = 'CL' AND date <= '2020-03-27' ORDER BY 2, 3")

    sans = tmp_path / "sans" / "energyrisk.db"
    api.yahoo_en_panne = True
    pipeline.mettre_a_jour(sans, AUJOURD_HUI, CLES)
    assert requete(sans, "SELECT * FROM variation WHERE code = 'CL' AND date <= '2020-03-27' ORDER BY 2, 3") == avec


def test_yahoo_seconde_mise_a_jour_incrementale(api, chemin):
    complet = eia_arretee(donnees_par_defaut(fin=date(2020, 7, 31)))
    api.donnees = {k: [(j, v) for j, v in lignes if j <= date(2020, 6, 30)] for k, lignes in complet.items()}
    lancer(chemin)
    assert par_code(lancer(chemin))["CL (Yahoo)"]["ajoutees"] == 0

    api.donnees = complet
    resume = par_code(lancer(chemin))

    assert resume["CL (Yahoo)"]["ajoutees"] == 23 and resume["CL (Yahoo)"]["dernier"] == "2020-07-31"
    assert requete(chemin, "SELECT MAX(date) FROM prix WHERE code = 'CL'") == [("2020-03-31",)]


def test_yahoo_seance_du_jour_jamais_retenue(api, chemin):
    api.donnees = eia_arretee(donnees_par_defaut())
    pipeline.mettre_a_jour(chemin, date(2020, 6, 30), CLES)   # le 30 juin est encore en cours
    assert requete(chemin, "SELECT MAX(date) FROM prix_yahoo WHERE code = 'CL'") == [("2020-06-29",)]


def test_yahoo_en_panne_fred_et_eia_mis_a_jour_quand_meme(api, chemin):
    api.donnees = eia_arretee(donnees_par_defaut())
    api.yahoo_en_panne = True

    resume = par_code(lancer(chemin))

    assert resume["CL (Yahoo)"]["statut"] == "ERREUR" and resume["CL (Yahoo)"]["dernier"] is None
    assert resume["WTI"]["statut"] == "OK" and resume["CL"]["statut"] == "OK" and resume["CL"]["ajoutees"] > 0
    assert compte(chemin, "prix_yahoo") == 0
    assert "FRED et EIA non concernés" in requete(chemin, "SELECT message FROM journal WHERE code = 'CL (Yahoo)'")[0][0]


def test_yahoo_en_desaccord_avec_l_eia_non_retenu(api, chemin):
    donnees = eia_arretee(donnees_par_defaut())
    donnees["CL=F"] = [(j, v * 1.1) for j, v in donnees["CL=F"]]
    api.donnees = donnees

    resume = par_code(lancer(chemin))

    assert resume["CL (Yahoo)"]["statut"] == "ERREUR" and resume["HO (Yahoo)"]["statut"] == "OK"
    assert requete(chemin, "SELECT COUNT(*) FROM prix_yahoo WHERE code = 'CL'") == [(0,)]
    assert "Écart médian de 10,000 %" in requete(chemin, "SELECT message FROM journal WHERE code = 'CL (Yahoo)'")[0][0]


def test_yahoo_agent_identifie_et_aucune_cle(api, chemin):
    lancer(chemin)
    adresses = [a for a in api.adresses if "yahoo" in a]
    assert len(adresses) == 4 and all("secrete" not in a for a in adresses)
    assert "EnergyRisk" in api.entetes["User-agent"] and "Mozilla" not in api.entetes["User-agent"]
