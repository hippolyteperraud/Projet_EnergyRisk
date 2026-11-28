"""Contrôle des lignes reçues des API (EF-D3, EF-D4)."""
from datetime import date

from energyrisk.controles import controler

AUJOURD_HUI = date(2026, 10, 31)


def test_lignes_valides_triees():
    resultat = controler([("2024-01-03", "71.5"), ("2024-01-02", 70)], None, AUJOURD_HUI)
    assert resultat.valides == [(date(2024, 1, 2), 70.0), (date(2024, 1, 3), 71.5)]
    assert resultat.ecartees == 0


def test_valeur_manquante_doublon_et_date_invalide_comptes():
    lignes = [("2024-01-02", "."), ("2024-01-03", "1"), ("2024-01-03", "2"), ("2024-13-01", "1"),
              ("2024-01-04", None), ("2024-01-05", "nan")]
    resultat = controler(lignes, None, AUJOURD_HUI)
    assert resultat.valides == [(date(2024, 1, 3), 1.0)]
    assert (resultat.manquantes, resultat.doublons, resultat.hors_periode) == (3, 1, 1)


def test_prix_negatif_garde():
    resultat = controler([("2020-04-20", "-36.98")], None, AUJOURD_HUI)
    assert resultat.valides == [(date(2020, 4, 20), -36.98)]


def test_dates_deja_en_base_ou_futures_ecartees():
    lignes = [("2024-01-02", "1"), ("2024-01-03", "2"), ("2026-11-02", "3")]
    resultat = controler(lignes, date(2024, 1, 2), AUJOURD_HUI)
    assert resultat.valides == [(date(2024, 1, 3), 2.0)]
    assert resultat.hors_periode == 2
