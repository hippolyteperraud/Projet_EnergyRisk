"""Prolongement des contrats par Yahoo Finance, après la dernière date de l'EIA (document 3, D19).

Au premier chargement, les cours de Yahoo sont comparés à ceux de l'EIA sur une période commune : s'ils
s'en écartent, ils ne sont pas retenus. Seules les dates postérieures à l'EIA sont gardées, jamais celle
du jour, dont la séance n'est pas terminée.
"""
from datetime import date, timedelta
from statistics import median

from energyrisk.controles import Controle, controler
from energyrisk.erreurs import ErreurSerie
from energyrisk.sources import yahoo

RECOUVREMENT_JOURS = 60     # période demandée avant la fin de l'EIA, pour la comparaison
MARGE_JOURS = 7             # une demande limitée à un week-end ou à un jour férié n'aurait aucun cours
COMMUNS_MIN = 10
ECART_MEDIAN_MAX = 0.005


def ecart_median(lignes: list[tuple[str, object]], officiels: dict[date, float]) -> tuple[float, int]:
    """Écart relatif médian avec les prix officiels, et nombre de jours communs."""
    ecarts = []
    for jour, valeur in lignes:
        officiel = officiels.get(date.fromisoformat(jour))
        if isinstance(valeur, (int, float)) and officiel is not None and officiel > 0:
            ecarts.append(abs(valeur / officiel - 1))
    return (median(ecarts), len(ecarts)) if ecarts else (float("inf"), 0)


def extraire(code: str, officiels: dict[date, float], derniere: date | None,
             aujourd_hui: date) -> tuple[Controle, str]:
    """Nouveaux cours contrôlés et message pour le journal ; ErreurSerie : le prolongement reste inchangé."""
    fin_eia = max(officiels)
    repere = fin_eia if derniere is None else max(fin_eia, derniere)
    marge = RECOUVREMENT_JOURS if derniere is None else MARGE_JOURS
    lignes = yahoo.extraire(code, repere - timedelta(days=marge), aujourd_hui)
    message = ""
    if derniere is None:
        ecart, communs = ecart_median(lignes, officiels)
        if communs < COMMUNS_MIN:
            raise ErreurSerie(f"Seulement {communs} jours communs avec l'EIA : cours non retenus.")
        if ecart > ECART_MEDIAN_MAX:
            raise ErreurSerie(f"Écart médian de {_pourcentage(ecart)} avec l'EIA : cours non retenus.")
        message = f"Écart médian avec l'EIA sur {communs} jours communs : {_pourcentage(ecart)}."
    nouvelles = [(jour, valeur) for jour, valeur in lignes if repere.isoformat() < jour < aujourd_hui.isoformat()]
    return controler(nouvelles, repere, aujourd_hui), message


def _pourcentage(part: float) -> str:
    return f"{part * 100:.3f} %".replace(".", ",")
