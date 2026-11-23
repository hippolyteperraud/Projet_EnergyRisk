"""Variations simples des prix (document 3, « Calculs », D8 et D9).

- Spot : entre deux cotations valides (prix > 0) consécutives, séparées d'au plus 3 jours ouvrés ;
  sinon la variation est écartée et comptée.
- Contrats : f_t = C1_t / C1_{t-1} - 1, sauf le lendemain d'une échéance : f_t = C1_t / C2_{t-1} - 1.
  Les jours ouvrés sont les jours présents dans les données.
- Hebdomadaire : semaines finissant le vendredi, datées du vendredi ; spot : entre les dernières
  cotations valides de deux semaines consécutives ; contrats : produit des (1 + f_t) de la semaine.
"""
from dataclasses import dataclass
from datetime import date, timedelta

ECART_MAX_JOURS_OUVRES = 3
CONTRATS_SANS_ESTIMATION = {"NG"}
ESTIMATION_MAX = 0.15       # au-delà, le mouvement du spot n'est pas attribué au contrat (WTI, avril 2020)


@dataclass(frozen=True)
class Variation:
    date: date
    valeur: float
    echeance: bool = False


def jours_ouvres_entre(debut: date, fin: date) -> int:
    """Nombre de jours du lundi au vendredi dans ]debut, fin]."""
    semaines, reste = divmod((fin - debut).days, 7)
    total = semaines * 5
    for decalage in range(1, reste + 1):
        if (debut + timedelta(days=decalage)).weekday() < 5:
            total += 1
    return total


def vendredi(jour: date) -> date:
    """Vendredi qui termine la semaine (samedi à vendredi) contenant ``jour``."""
    return jour + timedelta(days=(4 - jour.weekday()) % 7)


# ----------------------------------------------------------------------------- spot

def spot_quotidiennes(prix: list[tuple[date, float]]) -> tuple[list[Variation], list[date]]:
    """Variations quotidiennes, et dates écartées : prix non positif, ou interruption de plus de 3 jours ouvrés."""
    variations, ecartees = [], []
    precedent = None
    for jour, valeur in prix:
        if valeur <= 0:
            ecartees.append(jour)
            continue
        if precedent is not None:
            jour_prec, valeur_prec = precedent
            if jours_ouvres_entre(jour_prec, jour) <= ECART_MAX_JOURS_OUVRES:
                variations.append(Variation(jour, valeur / valeur_prec - 1))
            else:
                ecartees.append(jour)
        precedent = (jour, valeur)
    return variations, ecartees


def spot_hebdomadaires(prix: list[tuple[date, float]]) -> list[Variation]:
    derniers: dict[date, float] = {}
    for jour, valeur in prix:
        if valeur > 0:
            derniers[vendredi(jour)] = valeur  # prix triés : la dernière cotation de la semaine l'emporte
    variations = []
    semaines = sorted(derniers)
    for avant, apres in zip(semaines, semaines[1:]):
        if (apres - avant).days == 7:
            variations.append(Variation(apres, derniers[apres] / derniers[avant] - 1))
    return variations


# ----------------------------------------------------------------------------- échéances

def _jours_par_mois(jours: list[date]) -> dict[tuple[int, int], list[date]]:
    mois: dict[tuple[int, int], list[date]] = {}
    for jour in jours:
        mois.setdefault((jour.year, jour.month), []).append(jour)
    return mois


def dernier_jour_cotation(contrat: str, jours_du_mois: list[date]) -> date | None:
    """Dernier jour de cotation du contrat qui expire dans ce mois (mois précédant la livraison).

    ``jours_du_mois`` : jours ouvrés (présents dans les données) de ce mois, triés.
    CL : trois jours ouvrés avant le 25 (avant le jour ouvré qui précède le 25 si le 25 est chômé) ;
    HO et RB : dernier jour ouvré du mois ; NG : troisième jour ouvré avant la fin du mois.
    """
    if contrat == "CL":
        avant_25 = [j for j in jours_du_mois if j.day <= 25]
        if not avant_25:
            return None
        repere = len(avant_25) - 1  # le 25, ou le dernier jour ouvré qui le précède
        return jours_du_mois[repere - 3] if repere >= 3 else None
    if contrat in ("HO", "RB"):
        return jours_du_mois[-1] if jours_du_mois else None
    if contrat == "NG":
        return jours_du_mois[-3] if len(jours_du_mois) >= 3 else None
    raise ValueError(f"contrat inconnu : {contrat}")


def _jours_de_semaine_restants(jour: date) -> list[date]:
    """Jours du lundi au vendredi qui suivent ``jour`` dans son mois."""
    restants = []
    suivant = jour + timedelta(days=1)
    while suivant.month == jour.month:
        if suivant.weekday() < 5:
            restants.append(suivant)
        suivant += timedelta(days=1)
    return restants


def echeances(contrat: str, jours: list[date]) -> set[date]:
    """Derniers jours de cotation de chaque mois des données dont l'échéance est connue.

    Le premier mois n'est retenu que s'il commence dans les 3 premiers jours. Le dernier peut être
    incomplet : ses jours à venir sont supposés être les jours de semaine restants, et son échéance n'est
    retenue que si les données l'atteignent. Un jour férié à venir peut la décaler d'un jour, jusqu'à ce
    que les données du mois soient complètes, car les variations sont recalculées à chaque mise à jour.
    """
    mois = _jours_par_mois(jours)
    cles = sorted(mois)
    resultat = set()
    for cle in cles:
        jours_du_mois = mois[cle]
        if cle == cles[0] and jours_du_mois[0].day > 3:
            continue
        if cle == cles[-1]:
            jour = dernier_jour_cotation(contrat, jours_du_mois + _jours_de_semaine_restants(jours_du_mois[-1]))
            if jour is not None and jour <= jours_du_mois[-1]:
                resultat.add(jour)
            continue
        jour = dernier_jour_cotation(contrat, jours_du_mois)
        if jour is not None:
            resultat.add(jour)
    return resultat


# ----------------------------------------------------------------------------- contrats

def contrat_quotidiennes(contrat: str, c1: list[tuple[date, float]],
                         c2: list[tuple[date, float]]) -> tuple[list[Variation], list[date]]:
    """Variations continues du contrat 1, corrigées des changements d'échéance."""
    jours = [jour for jour, _ in c1]
    fins = echeances(contrat, jours)
    prix_c2 = dict(c2)
    variations, ecartees = [], []
    precedent = None  # dernière cotation valide du contrat 1
    for indice, (jour, valeur) in enumerate(c1):
        veille = jours[indice - 1] if indice > 0 else None
        if valeur <= 0:
            ecartees.append(jour)
            continue
        if veille is not None and veille in fins:
            # lendemain d'une échéance : la référence est le contrat 2 de la veille
            reference = prix_c2.get(veille)
            if reference is not None and reference > 0:
                variations.append(Variation(jour, valeur / reference - 1, True))
            else:
                ecartees.append(jour)
        elif precedent is not None:
            jour_prec, valeur_prec = precedent
            echeance_sautee = any(jour_prec <= fin < jour for fin in fins)
            if echeance_sautee or jours_ouvres_entre(jour_prec, jour) > ECART_MAX_JOURS_OUVRES:
                ecartees.append(jour)
            else:
                variations.append(Variation(jour, valeur / valeur_prec - 1))
        precedent = (jour, valeur)
    return variations, ecartees


def lendemains_estimes(contrat: str, jours: list[date], spot: list[Variation]) -> list[Variation]:
    """Variations estimées des ``jours`` sans contrat 2, pour compléter la semaine du contrat (document 3, D19).

    Une semaine amputée d'un jour ne se compare plus à la semaine complète du spot : l'efficacité d'une couverture
    y perd de 3 à 4 points. Le spot de valorisation estime ce seul jour, jamais les variations quotidiennes ;
    à vérité connue (EIA, 2010-2024, 8 produits), l'erreur tombe à environ 1,2 point. Rien pour NG, dont le spot est
    trop éloigné du contrat, ni pour un mouvement du spot trop fort pour être attribué au contrat.
    """
    if contrat in CONTRATS_SANS_ESTIMATION:
        return []
    par_date = {variation.date: variation.valeur for variation in spot}
    return [Variation(jour, par_date[jour], True) for jour in jours
            if jour in par_date and abs(par_date[jour]) <= ESTIMATION_MAX]


def contrat_hebdomadaires(quotidiennes: list[Variation]) -> list[Variation]:
    semaines: dict[date, tuple[float, bool]] = {}
    for variation in quotidiennes:
        cle = vendredi(variation.date)
        facteur, echeance = semaines.get(cle, (1.0, False))
        semaines[cle] = (facteur * (1 + variation.valeur), echeance or variation.echeance)
    return [Variation(cle, facteur - 1, echeance) for cle, (facteur, echeance) in sorted(semaines.items())]
