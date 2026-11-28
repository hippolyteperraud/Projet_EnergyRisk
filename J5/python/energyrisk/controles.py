"""Contrôle des lignes reçues d'une API (EF-D3, EF-D4)."""
from dataclasses import dataclass, field
from datetime import date


@dataclass
class Controle:
    """Lignes retenues, triées par date, et anomalies comptées."""
    valides: list[tuple[date, float]] = field(default_factory=list)
    manquantes: int = 0     # valeur absente ou non numérique (FRED : « . »)
    doublons: int = 0       # date reçue deux fois
    hors_periode: int = 0   # date invalide, future, ou déjà en base

    @property
    def ecartees(self) -> int:
        return self.manquantes + self.doublons + self.hors_periode


def controler(lignes: list[tuple[str, object]], derniere: date | None, aujourd_hui: date) -> Controle:
    """Garde les lignes datées après ``derniere`` (au plus aujourd'hui), à valeur numérique, sans doublon.

    Un prix négatif ou nul est gardé tel quel (WTI du 20 avril 2020) : il est seulement exclu
    du calcul des variations (variations.py).
    """
    resultat = Controle()
    vues: set[date] = set()
    for texte_date, texte_valeur in lignes:
        try:
            jour = date.fromisoformat(str(texte_date))
        except ValueError:
            resultat.hors_periode += 1
            continue
        if jour > aujourd_hui or (derniere is not None and jour <= derniere):
            resultat.hors_periode += 1
            continue
        if jour in vues:
            resultat.doublons += 1
            continue
        try:
            valeur = float(texte_valeur)
        except (TypeError, ValueError):
            resultat.manquantes += 1
            continue
        if valeur != valeur or valeur in (float("inf"), float("-inf")):
            resultat.manquantes += 1
            continue
        vues.add(jour)
        resultat.valides.append((jour, valeur))
    resultat.valides.sort()
    return resultat
