"""Point d'entrée : ``python -m energyrisk maj --base <chemin>``.

``python -m energyrisk recoupement --entree <fichier.json>`` refait en NumPy les calculs de risque
et de couverture d'un jeu d'entrée (tests de recoupement Java -- Python, ENF-04).

Écrit un seul résumé JSON sur la sortie standard (document 3, « Échange Java -- Python »).
Code de sortie 0 dès que le protocole est respecté, même en cas d'erreur métier
(``"ok": false``, avec un code d'erreur et un message) ; toute autre sortie est une erreur technique.
"""
import argparse
import json
import sys
import time
from pathlib import Path

from energyrisk import VERSION_PROTOCOLE, calculs, pipeline
from energyrisk.erreurs import ErreurMetier


def maj(options: argparse.Namespace) -> dict:
    """Mise à jour des données FRED et EIA, contrats prolongés par Yahoo (UC1)."""
    return pipeline.mettre_a_jour(options.base)


def recoupement(options: argparse.Namespace) -> dict:
    """Calculs NumPy sur le jeu d'entrée écrit par un test Java."""
    return {"resultats": calculs.recouper(json.loads(options.entree.read_text(encoding="utf-8")))}


def lecteur_arguments() -> argparse.ArgumentParser:
    lecteur = argparse.ArgumentParser(prog="energyrisk")
    commandes = lecteur.add_subparsers(dest="commande", required=True)

    commande_maj = commandes.add_parser("maj", help="mettre à jour les données FRED et EIA, contrats prolongés par Yahoo")
    commande_maj.set_defaults(executer=maj)

    commande_maj.add_argument("--base", type=Path, required=True, help="chemin de la base SQLite")

    commande_recoupement = commandes.add_parser("recoupement", help="recouper en NumPy les calculs Java")
    commande_recoupement.add_argument("--entree", type=Path, required=True, help="jeu d'entrée JSON")
    commande_recoupement.set_defaults(executer=recoupement)
    return lecteur


def main(arguments: list[str] | None = None) -> int:
    options = lecteur_arguments().parse_args(arguments)
    debut = time.perf_counter()
    resume = {"version": VERSION_PROTOCOLE, "commande": options.commande}
    try:
        resume.update(ok=True, **options.executer(options))
    except ErreurMetier as erreur:
        resume.update(ok=False, erreur=erreur.code, message=str(erreur))
    resume["duree_s"] = round(time.perf_counter() - debut, 3)
    print(json.dumps(resume))  # ASCII pur : lisible quel que soit l'encodage de la console
    return 0


if __name__ == "__main__":
    sys.exit(main())
