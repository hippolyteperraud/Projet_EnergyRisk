"""Variations spot et contrats, échéances NYMEX (document 3, D8 et D9)."""
from datetime import date

import pytest

from energyrisk import variations as v
from tests.api_simulee import jours_ouvres


def test_jours_ouvres_entre():
    assert v.jours_ouvres_entre(date(2020, 4, 17), date(2020, 4, 21)) == 2   # vendredi -> mardi
    assert v.jours_ouvres_entre(date(2020, 4, 17), date(2020, 4, 23)) == 4
    assert v.jours_ouvres_entre(date(2020, 4, 13), date(2020, 4, 27)) == 10


def test_vendredi_termine_la_semaine():
    assert v.vendredi(date(2020, 4, 17)) == date(2020, 4, 17)
    assert v.vendredi(date(2020, 4, 13)) == date(2020, 4, 17)
    assert v.vendredi(date(2020, 4, 18)) == date(2020, 4, 24)   # samedi : semaine suivante


def test_prix_negatif_conserve_et_variation_du_17_au_21_avril():
    prix = [(date(2020, 4, 16), 19.87), (date(2020, 4, 17), 18.27),
            (date(2020, 4, 20), -36.98), (date(2020, 4, 21), 8.91)]
    variations, ecartees = v.spot_quotidiennes(prix)
    assert [x.date for x in variations] == [date(2020, 4, 17), date(2020, 4, 21)]
    assert variations[1].valeur == pytest.approx(8.91 / 18.27 - 1)   # environ -51 %
    assert ecartees == [date(2020, 4, 20)]


def test_interruption_de_plus_de_3_jours_ouvres_ecartee():
    prix = [(date(2020, 1, 6), 10.0), (date(2020, 1, 9), 11.0), (date(2020, 1, 16), 12.0)]
    variations, ecartees = v.spot_quotidiennes(prix)
    assert [x.date for x in variations] == [date(2020, 1, 9)]   # 3 jours ouvrés : gardée
    assert ecartees == [date(2020, 1, 16)]                       # 5 jours ouvrés : écartée


def test_spot_hebdomadaire_entre_vendredis_consecutifs():
    prix = [(date(2020, 1, 9), 10.0), (date(2020, 1, 10), 11.0),   # semaine du 10
            (date(2020, 1, 16), 12.1),                              # semaine du 17 (pas de vendredi)
            (date(2020, 1, 31), 13.0)]                              # semaine du 24 manquante
    hebdo = v.spot_hebdomadaires(prix)
    assert [x.date for x in hebdo] == [date(2020, 1, 17)]
    assert hebdo[0].valeur == pytest.approx(12.1 / 11.0 - 1)


@pytest.mark.parametrize("contrat, mois, attendu", [
    ("CL", (2020, 4), date(2020, 4, 21)),   # le 25 est un samedi : 3 jours avant le vendredi 24
    ("CL", (2024, 9), date(2024, 9, 20)),   # le 25 est un mercredi
    ("HO", (2024, 3), date(2024, 3, 29)),   # dernier jour ouvré (jours fériés ignorés ici)
    ("RB", (2024, 2), date(2024, 2, 29)),
    ("NG", (2024, 4), date(2024, 4, 26)),   # 3e jour ouvré avant la fin du mois
])
def test_dernier_jour_de_cotation(contrat, mois, attendu):
    annee, numero = mois
    debut = date(annee, numero, 1)
    fin = date(annee + (numero == 12), numero % 12 + 1, 1)
    jours = [j for j in jours_ouvres(debut, fin) if j.month == numero]
    assert v.dernier_jour_cotation(contrat, jours) == attendu


def test_jours_absents_des_donnees_comptent_comme_chomes():
    jours = [j for j in jours_ouvres(date(2020, 4, 1), date(2020, 4, 30)) if j != date(2020, 4, 10)]
    assert v.dernier_jour_cotation("CL", jours) == date(2020, 4, 21)
    jours_mars = [j for j in jours_ouvres(date(2024, 3, 1), date(2024, 3, 31)) if j != date(2024, 3, 29)]
    assert v.dernier_jour_cotation("HO", jours_mars) == date(2024, 3, 28)   # Vendredi saint chômé


def test_dernier_mois_incomplet_ignore():
    jours = jours_ouvres(date(2024, 3, 1), date(2024, 4, 5))   # fin des données EIA
    assert v.echeances("HO", jours) == {date(2024, 3, 29)}
    assert v.echeances("CL", jours) == {date(2024, 3, 20)}   # le 25 mars 2024 est un lundi


@pytest.mark.parametrize("contrat, fin_donnees, echeance", [
    ("CL", date(2024, 3, 21), date(2024, 3, 20)),   # lendemain de l'échéance : le 25 n'est pas encore atteint
    ("CL", date(2024, 3, 20), date(2024, 3, 20)),
    ("NG", date(2024, 2, 28), date(2024, 2, 27)),   # 3e jour ouvré avant la fin de février
])
def test_echeance_du_mois_en_cours_reconnue_des_qu_elle_est_atteinte(contrat, fin_donnees, echeance):
    jours = jours_ouvres(date(fin_donnees.year, fin_donnees.month, 1), fin_donnees)
    assert v.echeances(contrat, jours) == {echeance}


def test_jour_ferie_a_venir_echeance_estimee_puis_corrigee():
    jours = jours_ouvres(date(2024, 3, 1), date(2024, 3, 28))   # le vendredi saint 29 mars n'est pas encore connu
    assert v.echeances("NG", jours) == {date(2024, 3, 27)}
    assert date(2024, 3, 26) in v.echeances("NG", jours + [date(2024, 4, 1)])   # mois complet : la vraie échéance


def test_echeance_du_mois_en_cours_pas_avant_qu_elle_soit_atteinte():
    assert v.echeances("CL", jours_ouvres(date(2024, 3, 1), date(2024, 3, 19))) == set()
    assert v.echeances("NG", jours_ouvres(date(2024, 3, 1), date(2024, 3, 25))) == set()


def test_le_saut_du_mois_en_cours_n_entre_pas_dans_les_variations():
    jours = jours_ouvres(date(2024, 3, 1), date(2024, 3, 21))
    c1 = [(j, 80.0 + (5 if j > date(2024, 3, 20) else 0)) for j in jours]   # le nouveau contrat cote 5 $ plus haut
    variations, ecartees = v.contrat_quotidiennes("CL", c1, [])
    assert ecartees == [date(2024, 3, 21)]
    assert all(x.valeur == 0 for x in variations)


def test_correction_des_echeances():
    jours = jours_ouvres(date(2020, 3, 2), date(2020, 5, 29))
    fins = v.echeances("CL", jours)
    assert date(2020, 4, 21) in fins
    c1, c2, decalage = [], [], 0.0
    for i, jour in enumerate(jours):
        c1.append((jour, 30 + 0.01 * i + decalage))
        c2.append((jour, 31 + 0.01 * i + decalage))
        if jour in fins:
            decalage += 1   # le nouveau contrat 1 cote au niveau de l'ancien contrat 2
    corrigees, ecartees = v.contrat_quotidiennes("CL", c1, c2)
    brutes, _ = v.spot_quotidiennes(c1)

    assert not ecartees
    assert max(abs(x.valeur) for x in corrigees) < 0.001
    assert max(abs(x.valeur) for x in brutes) > 0.02          # sans correction : saut à l'échéance
    lendemain = next(x for x in corrigees if x.date == date(2020, 4, 22))
    assert lendemain.echeance and lendemain.valeur == pytest.approx(c1[jours.index(date(2020, 4, 22))][1]
                                                                    / c2[jours.index(date(2020, 4, 21))][1] - 1)


def test_lendemain_estime_par_le_spot():
    spot = [v.Variation(date(2024, 4, 9), 0.02), v.Variation(date(2024, 4, 10), -0.16), v.Variation(date(2024, 4, 11), 0.03)]
    jours = [date(2024, 4, 9), date(2024, 4, 10), date(2024, 4, 12)]
    assert v.lendemains_estimes("CL", jours, spot) == [v.Variation(date(2024, 4, 9), 0.02, True)]   # -16 % : trop fort ; le 12 : pas de spot
    assert v.lendemains_estimes("NG", jours, spot) == []


def test_semaine_completee_par_le_jour_estime():
    quotidiennes = [v.Variation(date(2024, 4, 8), 0.01)]
    estimes = [v.Variation(date(2024, 4, 9), 0.02, True)]
    semaine = v.contrat_hebdomadaires(quotidiennes + estimes)[0]
    assert semaine.date == date(2024, 4, 12) and semaine.echeance
    assert semaine.valeur == pytest.approx(1.01 * 1.02 - 1)


def test_contrat_hebdomadaire_compose_les_variations():
    quotidiennes = [v.Variation(date(2020, 1, 13), 0.01), v.Variation(date(2020, 1, 14), -0.02, True),
                    v.Variation(date(2020, 1, 21), 0.03)]
    hebdo = v.contrat_hebdomadaires(quotidiennes)
    assert [x.date for x in hebdo] == [date(2020, 1, 17), date(2020, 1, 24)]
    assert hebdo[0].valeur == pytest.approx(1.01 * 0.98 - 1) and hebdo[0].echeance
    assert not hebdo[1].echeance
