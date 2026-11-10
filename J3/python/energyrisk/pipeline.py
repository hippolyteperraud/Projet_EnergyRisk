"""Pipeline de mise à jour (UC1 ; document 3, D6 et D7) : extraire, contrôler, transformer, charger.

- Incrémental : chaque série ne demande que les dates postérieures à sa dernière date en base.
- Idempotent : relancé sans donnée nouvelle, il n'écrit que le journal.
- Une clé refusée ou un réseau indisponible arrête tout avant la moindre écriture de données.
- Une réponse inutilisable pour une série laisse cette série inchangée ; les autres sont mises à jour.
- Toutes les écritures de données se font dans une seule transaction.
- Yahoo prolonge les contrats après l'EIA (D19), à part : sa panne ou son désaccord avec l'EIA laisse ce
  prolongement inchangé, sans jamais arrêter la mise à jour de FRED et de l'EIA.
"""
import os
from datetime import date, datetime, timedelta
from pathlib import Path

from energyrisk import base, prolongement, variations
from energyrisk.catalogue import SERIES, Serie, echeance_2
from energyrisk.controles import Controle, controler
from energyrisk.erreurs import ErreurMetier, ErreurSerie
from energyrisk.sources import eia, fred

VARIABLES_CLES = {"FRED": "FRED_API_KEY", "EIA": "EIA_API_KEY"}
SOURCE_YAHOO = "Yahoo"
CONTRATS = [serie.code for serie in SERIES if serie.est_contrat_1]


def etiquette_yahoo(code: str) -> str:
    """Nom du prolongement dans le résumé et le journal : le contrat de l'EIA garde son propre nom."""
    return f"{code} (Yahoo)"


def lire_cles() -> dict[str, str]:
    cles = {}
    for source, variable in VARIABLES_CLES.items():
        valeur = os.environ.get(variable, "").strip()
        if not valeur:
            raise ErreurMetier("CLE_ABSENTE", f"Variable d'environnement {variable} absente : "
                                              f"clé gratuite à créer sur le site de {source}.")
        cles[source] = valeur
    return cles


def extraire(serie: Serie, debut: date | None, cle: str) -> list[tuple[str, object]]:
    if serie.source == "FRED":
        return fred.extraire(serie.identifiant, debut, cle)
    return eia.extraire(serie.route, serie.identifiant, debut, cle)


def horodatage() -> str:
    return datetime.now().isoformat(timespec="seconds")


def mettre_a_jour(chemin: Path, aujourd_hui: date | None = None, cles: dict[str, str] | None = None) -> dict:
    """Met la base à jour et renvoie le résumé : {"series": [...]}. Erreur bloquante : ErreurMetier."""
    aujourd_hui = aujourd_hui or date.today()
    debut = horodatage()
    base.initialiser(chemin)
    cles = cles or lire_cles()
    connexion = base.ouvrir(chemin)
    try:
        dernieres = base.dernieres_dates(connexion)

        # 1. Extraction (réseau) : rien n'est écrit tant que toutes les séries ne sont pas reçues.
        recus: dict[str, list] = {}
        erreurs: dict[str, str] = {}
        for serie in SERIES:
            derniere = dernieres.get(serie.code)
            depuis = derniere + timedelta(days=1) if derniere else None
            try:
                recus[serie.code] = extraire(serie, depuis, cles[serie.source])
            except ErreurSerie as erreur:
                erreurs[serie.code] = str(erreur)
            except ErreurMetier as erreur:
                with connexion:
                    base.journaliser(connexion, debut, horodatage(), serie.source, serie.code,
                                     0, 0, "ERREUR", f"{erreur.code} : {erreur} Base inchangée.")
                raise

        # 2. Contrôle
        controles: dict[str, Controle] = {code: controler(lignes, dernieres.get(code), aujourd_hui)
                                          for code, lignes in recus.items()}

        # 2 bis. Prolongement des contrats par Yahoo, après les prix officiels qui viennent d'être reçus
        dernieres_yahoo = base.dernieres_dates_yahoo(connexion)
        yahoo: dict[str, Controle] = {}
        messages_yahoo: dict[str, str] = {}
        erreurs_yahoo: dict[str, str] = {}
        for code in CONTRATS:
            officiels = dict(base.prix(connexion, code))
            if code in controles:
                officiels.update(controles[code].valides)
            if not officiels:
                erreurs_yahoo[code] = "Contrat sans prix de l'EIA : pas de prolongement."
                continue
            try:
                yahoo[code], messages_yahoo[code] = prolongement.extraire(
                    code, officiels, dernieres_yahoo.get(code), aujourd_hui)
            except ErreurSerie as erreur:
                erreurs_yahoo[code] = str(erreur)

        # 3 et 4. Transformation et chargement, en une transaction
        with connexion:
            base.ecrire_catalogue(connexion)
            for code, controle in controles.items():
                base.ajouter_prix(connexion, code, controle.valides)
            for code, controle in yahoo.items():
                base.ajouter_prix_yahoo(connexion, code, controle.valides)
            modifiees = {code for code, controle in controles.items() if controle.valides}
            modifiees_yahoo = {code for code, controle in yahoo.items() if controle.valides}
            ecartees_variations, lendemains_yahoo = recalculer_variations(
                connexion, modifiees, dernieres, modifiees_yahoo, dernieres_yahoo)

            apres = base.dernieres_dates(connexion)
            resume = []
            for serie in SERIES:
                if serie.code in erreurs:
                    ajoutees, ecartees, statut, message = 0, 0, "ERREUR", erreurs[serie.code] + " Série inchangée."
                else:
                    controle = controles[serie.code]
                    ajoutees = len(controle.valides)
                    ecartees = controle.ecartees + ecartees_variations.get(serie.code, 0)
                    statut, message = "OK", detail(controle, ecartees_variations.get(serie.code, 0))
                base.journaliser(connexion, debut, horodatage(), serie.source, serie.code,
                                 ajoutees, ecartees, statut, message)
                dernier = apres.get(serie.code)
                resume.append({"code": serie.code, "source": serie.source, "ajoutees": ajoutees,
                               "ecartees": ecartees, "dernier": dernier.isoformat() if dernier else None,
                               "statut": statut})
            apres_yahoo = base.dernieres_dates_yahoo(connexion)
            for code in CONTRATS:
                ajoutees, ecartees, statut, message = 0, 0, "ERREUR", ""
                if code in erreurs_yahoo:
                    message = f"Yahoo Finance : {erreurs_yahoo[code]} Prolongement inchangé ; FRED et EIA non concernés."
                else:
                    controle = yahoo[code]
                    lendemains = lendemains_yahoo.get(code, 0)
                    ajoutees, ecartees, statut = len(controle.valides), controle.ecartees + lendemains, "OK"
                    message = detail_yahoo(controle, lendemains, messages_yahoo[code])
                base.journaliser(connexion, debut, horodatage(), SOURCE_YAHOO, etiquette_yahoo(code),
                                 ajoutees, ecartees, statut, message)
                dernier = apres_yahoo.get(code)
                resume.append({"code": etiquette_yahoo(code), "source": SOURCE_YAHOO, "ajoutees": ajoutees,
                               "ecartees": ecartees, "dernier": dernier.isoformat() if dernier else None,
                               "statut": statut})
        return {"series": resume}
    finally:
        connexion.close()


def recalculer_variations(connexion, modifiees: set[str], dernieres: dict[str, date], modifiees_yahoo: set[str],
                          dernieres_yahoo: dict[str, date]) -> tuple[dict[str, int], dict[str, int]]:
    """Recalcule les variations des séries dont les prix ont changé ; renvoie, par série, le nombre de variations
    écartées parmi les nouvelles dates : d'une part les dates officielles, d'autre part celles de Yahoo, où le
    lendemain d'une échéance est écarté faute de contrat 2."""
    ecartees: dict[str, int] = {}
    ecartees_yahoo: dict[str, int] = {}
    fins_eia = base.dernieres_dates(connexion)
    for serie in SERIES:
        if serie.est_contrat and not serie.est_contrat_1:
            continue  # le contrat 2 sert seulement à corriger les échéances du contrat 1
        if serie.est_contrat:
            if not {serie.code, echeance_2(serie.code)} & modifiees and serie.code not in modifiees_yahoo:
                continue
            quotidiennes, dates_ecartees = variations.contrat_quotidiennes(
                serie.code, base.prix_contrat(connexion, serie.code), base.prix(connexion, echeance_2(serie.code)))
            # Après l'EIA, le lendemain d'une échéance manque, faute de contrat 2 : le spot l'estime pour sa semaine
            fin_eia = fins_eia.get(serie.code, date.max)
            spot, _ = variations.spot_quotidiennes(base.prix(connexion, serie.valorisation))
            estimes = variations.lendemains_estimes(serie.code, [j for j in dates_ecartees if j > fin_eia], spot)
            hebdomadaires = variations.contrat_hebdomadaires(quotidiennes + estimes)
        else:
            if serie.code not in modifiees:
                continue
            prix = base.prix(connexion, serie.code)
            quotidiennes, dates_ecartees = variations.spot_quotidiennes(prix)
            hebdomadaires = variations.spot_hebdomadaires(prix)
        base.remplacer_variations(connexion, serie.code, quotidiennes, hebdomadaires)
        derniere = dernieres.get(serie.code)
        fin_eia = fins_eia.get(serie.code, date.max) if serie.est_contrat else date.max
        repere_yahoo = max(fin_eia, dernieres_yahoo.get(serie.code, fin_eia))
        ecartees[serie.code] = sum(1 for jour in dates_ecartees if jour <= fin_eia and (derniere is None or jour > derniere))
        ecartees_yahoo[serie.code] = sum(1 for jour in dates_ecartees if jour > repere_yahoo)
    return ecartees, ecartees_yahoo


def detail_yahoo(controle: Controle, lendemains: int, verification: str) -> str:
    parties = [verification] if verification else []
    if lendemains:
        parties.append(f"{lendemains} lendemain(s) d'échéance écarté(s), faute de contrat 2.")
    suite = detail(controle, 0)
    if suite:
        parties.append(suite)
    return "Yahoo Finance : " + " ".join(parties)


def detail(controle: Controle, variations_ecartees: int) -> str:
    parties = []
    if controle.manquantes:
        parties.append(f"{controle.manquantes} valeur(s) manquante(s)")
    if controle.doublons:
        parties.append(f"{controle.doublons} doublon(s)")
    if controle.hors_periode:
        parties.append(f"{controle.hors_periode} date(s) invalide(s) ou déjà en base")
    if variations_ecartees:
        parties.append(f"{variations_ecartees} variation(s) écartée(s) (prix non positif ou interruption)")
    return "; ".join(parties) if parties else ("Aucune nouvelle donnée." if not controle.valides else "")

