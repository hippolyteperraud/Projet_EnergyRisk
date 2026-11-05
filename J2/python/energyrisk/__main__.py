"""Point d'entrée : ``python -m energyrisk maj --base <chemin>``.

Écrit un seul résumé JSON sur la sortie standard (document 3, « Échange Java -- Python »).
Code de sortie 0 dès que le protocole est respecté, même en cas d'erreur métier
(``"ok": false``, avec un code d'erreur et un message) ; toute autre sortie est une erreur technique.
"""
import argparse
import json
import sys
import time
from pathlib import Path

from energyrisk import VERSION_PROTOCOLE, base
from energyrisk.erreurs import ErreurMetier


def maj(options: argparse.Namespace) -> dict:
    """Premier appel depuis Java : applique le schéma à la base ; le pipeline de données arrive au jalon J3."""
    base.initialiser(options.base)
    return {"series": []}


def lecteur_arguments() -> argparse.ArgumentParser:
    lecteur = argparse.ArgumentParser(prog="energyrisk")
    commandes = lecteur.add_subparsers(dest="commande", required=True)

    commande_maj = commandes.add_parser("maj", help="créer la base de données")
    commande_maj.set_defaults(executer=maj)

    commande_maj.add_argument("--base", type=Path, required=True, help="chemin de la base SQLite")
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
