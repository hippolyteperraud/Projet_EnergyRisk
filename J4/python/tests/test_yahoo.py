"""Source Yahoo Finance et contrôle de recouvrement avec l'EIA (document 3, D19), sans réseau."""
import io
import json
import urllib.error
from datetime import date, datetime, timezone

import pytest

from energyrisk import prolongement
from energyrisk.erreurs import ErreurSerie
from energyrisk.sources import http, yahoo


def reponse(contenu):
    class Reponse(io.BytesIO):
        def __enter__(self):
            return self

        def __exit__(self, *erreur):
            self.close()

    return lambda requete, timeout=None: Reponse(json.dumps(contenu).encode())


def graphique(temps, cours):
    return {"chart": {"error": None, "result": [{"timestamp": temps, "indicators": {"quote": [{"close": cours}]}}]}}


def instant(annee, mois, jour, heure):
    return int(datetime(annee, mois, jour, heure, tzinfo=timezone.utc).timestamp())


def test_la_date_de_cotation_est_juste_en_ete_comme_en_hiver(monkeypatch):
    # 0 h à New York : 4 h UTC en été, 5 h UTC en hiver ; les séances récentes portent une heure de journée
    monkeypatch.setattr(http, "ouvrir", reponse(graphique(
        [instant(2024, 7, 1, 4), instant(2024, 1, 2, 5), instant(2026, 11, 2, 14)], [80.5, 70.25, None])))

    lignes = yahoo.extraire("CL", date(2024, 1, 1), date(2026, 11, 3))

    assert lignes == [("2024-07-01", 80.5), ("2024-01-02", 70.25), ("2026-11-02", None)]


def test_periode_sans_cours(monkeypatch):
    monkeypatch.setattr(http, "ouvrir", reponse({"chart": {"error": None, "result": [{"meta": {}, "indicators": {"quote": [{}]}}]}}))
    assert yahoo.extraire("CL", date(2024, 1, 1), date(2024, 1, 2)) == []


@pytest.mark.parametrize("contenu", [{"chart": {"result": None, "error": {"code": "Not Found"}}}, {"autre": 1}, {"chart": {"result": []}}])
def test_reponse_inutilisable(monkeypatch, contenu):
    monkeypatch.setattr(http, "ouvrir", reponse(contenu))
    with pytest.raises(ErreurSerie):
        yahoo.extraire("CL", date(2024, 1, 1), date(2024, 2, 1))


def test_longueurs_incoherentes(monkeypatch):
    monkeypatch.setattr(http, "ouvrir", reponse(graphique([instant(2024, 7, 1, 4)], [1.0, 2.0])))
    with pytest.raises(ErreurSerie):
        yahoo.extraire("CL", date(2024, 1, 1), date(2024, 2, 1))


@pytest.mark.parametrize("code_http", [403, 429, 500])
def test_une_panne_n_arrete_pas_la_mise_a_jour(monkeypatch, code_http):
    def refus(requete, timeout=None):
        raise urllib.error.HTTPError("adresse", code_http, "refus", {}, io.BytesIO(b""))

    monkeypatch.setattr(http, "ouvrir", refus)
    monkeypatch.setattr(http, "attendre", lambda secondes: None)
    with pytest.raises(ErreurSerie) as erreur:                 # et non ErreurMetier, qui arrêterait tout
        yahoo.extraire("CL", date(2024, 1, 1), date(2024, 2, 1))
    assert "indisponible" in str(erreur.value) and "lé" not in str(erreur.value).split("(")[0]


# ----------------------------------------------------------------------------- recouvrement avec l'EIA

OFFICIELS = {date(2024, 3, j): 80.0 + j for j in range(1, 16)}


def cours(facteur=1.0, jours=range(1, 16)):
    return [(date(2024, 3, j).isoformat(), (80.0 + j) * facteur) for j in jours]


def test_ecart_median_ignore_les_cours_absents_et_les_prix_non_positifs():
    officiels = {date(2024, 3, 1): 100.0, date(2024, 3, 2): -5.0, date(2024, 3, 3): 100.0}
    lignes = [("2024-03-01", 101.0), ("2024-03-02", 50.0), ("2024-03-03", None), ("2024-03-04", 1.0)]
    assert prolongement.ecart_median(lignes, officiels) == (pytest.approx(0.01), 1)
    assert prolongement.ecart_median([], officiels)[1] == 0


def test_premier_chargement_garde_seulement_l_apres_eia(monkeypatch):
    suite = [("2024-03-18", 96.0), ("2024-03-19", None), ("2024-03-20", 97.0), ("2024-03-21", 98.0)]
    monkeypatch.setattr(yahoo, "extraire", lambda code, debut, fin: cours() + suite)

    controle, message = prolongement.extraire("CL", OFFICIELS, None, date(2024, 3, 21))

    assert controle.valides == [(date(2024, 3, 18), 96.0), (date(2024, 3, 20), 97.0)]   # le 21 : séance en cours
    assert controle.manquantes == 1 and controle.hors_periode == 0
    assert message == "Écart médian avec l'EIA sur 15 jours communs : 0,000 %."


def test_premier_chargement_demande_une_periode_commune(monkeypatch):
    demandes = []
    monkeypatch.setattr(yahoo, "extraire", lambda code, debut, fin: demandes.append((debut, fin)) or cours())
    prolongement.extraire("CL", OFFICIELS, None, date(2024, 4, 1))
    assert demandes == [(date(2024, 1, 15), date(2024, 4, 1))]


def test_desaccord_avec_l_eia_refuse(monkeypatch):
    monkeypatch.setattr(yahoo, "extraire", lambda code, debut, fin: cours(1.02))
    with pytest.raises(ErreurSerie, match="Écart médian de 2,000 %"):
        prolongement.extraire("CL", OFFICIELS, None, date(2024, 4, 1))


def test_recouvrement_insuffisant_refuse(monkeypatch):
    monkeypatch.setattr(yahoo, "extraire", lambda code, debut, fin: cours(jours=range(1, 5)))
    with pytest.raises(ErreurSerie, match="4 jours communs"):
        prolongement.extraire("CL", OFFICIELS, None, date(2024, 4, 1))


def test_mise_a_jour_suivante_sans_recouvrement_ni_doublon(monkeypatch):
    demandes = []
    lignes = [("2024-04-08", 90.0), ("2024-04-09", 91.0), ("2024-04-10", 92.0)]
    monkeypatch.setattr(yahoo, "extraire", lambda code, debut, fin: demandes.append(debut) or lignes)

    controle, message = prolongement.extraire("CL", OFFICIELS, date(2024, 4, 9), date(2024, 4, 15))

    assert controle.valides == [(date(2024, 4, 10), 92.0)] and message == ""
    assert demandes == [date(2024, 4, 2)]                       # marge : un week-end seul n'aurait aucun cours


def test_l_eia_reprend_la_main_si_elle_publie_de_nouveau(monkeypatch):
    officiels = {**OFFICIELS, date(2024, 5, 1): 95.0}
    monkeypatch.setattr(yahoo, "extraire", lambda code, debut, fin: [("2024-04-30", 90.0), ("2024-05-02", 96.0)])
    controle, _ = prolongement.extraire("CL", officiels, date(2024, 4, 30), date(2024, 5, 10))
    assert controle.valides == [(date(2024, 5, 2), 96.0)]
