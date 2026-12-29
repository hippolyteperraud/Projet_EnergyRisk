"""Remplit une base avec le vrai pipeline, sur les API simulées (tests d'intégration Java).

Usage, depuis python/ : ``python -m tests.remplir_base <chemin de la base> [AAAA-MM-JJ de fin]``.
"""
import json
import sys
from datetime import date
from pathlib import Path

from energyrisk import pipeline
from energyrisk.sources import http
from tests.api_simulee import ApiSimulee, donnees_par_defaut


def main(arguments: list[str]) -> int:
    chemin = Path(arguments[0])
    fin = date.fromisoformat(arguments[1]) if len(arguments) > 1 else date(2021, 12, 31)
    http.ouvrir = ApiSimulee(donnees_par_defaut(fin=fin))
    http.attendre = lambda secondes: None
    resume = pipeline.mettre_a_jour(chemin, date(2026, 10, 31), {"FRED": "simulee", "EIA": "simulee"})
    print(json.dumps({"ok": True, "series": len(resume["series"])}))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
