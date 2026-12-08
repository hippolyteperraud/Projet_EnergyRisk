"""Met à jour les prix de banc_v2.json à partir de FRED (mêmes séries que catalogue.py).

Usage (depuis le dossier python/, FRED_API_KEY définie) :

    python maj_prix_banc.py                      # simulation : affiche l'ancien et le nouveau prix
    python maj_prix_banc.py --date 2026-11-27    # clôture d'un jour précis
    python maj_prix_banc.py --ecrire             # réécrit le JSON
    python maj_prix_banc.py --ecrire --version banc-v3 --sortie banc_v3.json

Règles :
- produit physique : dernier prix spot de sa série FRED ;
- contrat : spot du produit qui le valorise (CL <- WTI, RB <- ESSENCE, NG <- GAZ, HO <- DIESEL_NY),
  comme dans le catalogue ; il n'y a donc pas de prix de contrat à part dans le JSON ;
- tous les prix portent sur UNE MÊME date : la date demandée, ou à défaut la dernière date où les
  séries ont toutes une valeur. Une série sans valeur ce jour-là arrête le script (rien n'est écrit) ;
- seuls les champs "prix" (et "version" si demandé) changent ; positions et libellés sont intouchés.
"""
import argparse
import json
import os
import sys
from datetime import date, timedelta
from pathlib import Path

from energyrisk.catalogue import PAR_CODE
from energyrisk.erreurs import ErreurMetier, ErreurSerie
from energyrisk.sources import fred

JSON_PAR_DEFAUT = (Path(__file__).resolve().parent.parent
                   / "src/main/resources/fr/insa/energyrisk/ia/banc_v2.json")
FENETRE_JOURS = 14  # historique demandé avant la date visée, pour passer week-ends et jours fériés


def serie_de_prix(code: str) -> str:
    """Code de la série FRED qui donne le prix de l'instrument ``code`` du JSON."""
    serie = PAR_CODE[code]
    if serie.est_contrat:
        serie = PAR_CODE[serie.valorisation]
    return serie.code


def valeurs_par_jour(lignes) -> dict[str, float]:
    """(date, valeur brute) -> {date: prix} ; FRED note « . » un jour sans cotation."""
    jours = {}
    for jour, brut in lignes:
        try:
            jours[jour] = float(brut)
        except (TypeError, ValueError):
            continue
    return jours


def choisir_date(series: dict[str, dict[str, float]], voulue: str | None) -> str:
    if voulue is not None:
        manquantes = sorted(code for code, jours in series.items() if voulue not in jours)
        if manquantes:
            raise ErreurSerie(f"Pas de prix le {voulue} pour : {', '.join(manquantes)} "
                              "(week-end, jour férié ou publication en retard).")
        return voulue
    communes = set.intersection(*(set(jours) for jours in series.values()))
    if not communes:
        raise ErreurSerie("Aucune date où toutes les séries ont un prix.")
    return max(communes)


def nouveaux_prix(instruments: dict, cle: str, voulue: str | None) -> tuple[str, dict[str, float]]:
    fin = date.fromisoformat(voulue) if voulue else date.today()
    debut = fin - timedelta(days=FENETRE_JOURS)
    codes = sorted({serie_de_prix(code) for code in instruments})
    series = {}
    for code in codes:
        lignes = fred.extraire(PAR_CODE[code].identifiant, debut, cle)
        series[code] = valeurs_par_jour(j for j in lignes if j[0] <= fin.isoformat())
    jour = choisir_date(series, voulue)
    return jour, {code: series[serie_de_prix(code)][jour] for code in instruments}


def main(argv=None) -> int:
    analyseur = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    analyseur.add_argument("--json", type=Path, default=JSON_PAR_DEFAUT, help="JSON à lire")
    analyseur.add_argument("--date", help="date de clôture AAAA-MM-JJ (défaut : dernière date commune)")
    analyseur.add_argument("--ecrire", action="store_true", help="écrire le résultat (sinon simulation)")
    analyseur.add_argument("--sortie", type=Path, help="fichier de sortie (défaut : le JSON lu)")
    analyseur.add_argument("--version", help='nouvelle valeur du champ "version", ex. banc-v3')
    args = analyseur.parse_args(argv)

    cle = os.environ.get("FRED_API_KEY")
    if not cle:
        print("FRED_API_KEY n'est pas définie (setx FRED_API_KEY \"...\", puis nouveau terminal).", file=sys.stderr)
        return 2

    banc = json.loads(args.json.read_text(encoding="utf-8"))
    try:
        jour, prix = nouveaux_prix(banc["instruments"], cle, args.date)
    except (ErreurMetier, ErreurSerie) as erreur:
        print(f"Échec, rien n'a été écrit : {erreur}", file=sys.stderr)
        return 1

    print(f"Prix du {jour}")
    print(f"{'instrument':<10} {'ancien':>9} {'nouveau':>9} {'var.':>8}")
    for code, instrument in banc["instruments"].items():
        ancien, nouveau = instrument["prix"], prix[code]
        print(f"{code:<10} {ancien:>9} {nouveau:>9} {(nouveau / ancien - 1) * 100:>+7.1f}%")
        instrument["prix"] = nouveau
    if args.version:
        banc["version"] = args.version

    if not args.ecrire:
        print("Simulation : rien n'a été écrit (ajouter --ecrire).")
        return 0
    sortie = args.sortie or args.json
    sortie.write_text(json.dumps(banc, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"Écrit : {sortie}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
