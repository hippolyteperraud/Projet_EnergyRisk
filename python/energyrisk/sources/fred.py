"""Extraction des prix spot quotidiens depuis l'API FRED (https://fred.stlouisfed.org/docs/api/)."""
import urllib.parse
from datetime import date

from energyrisk.erreurs import ErreurSerie
from energyrisk.sources.http import lire_json

ADRESSE = "https://api.stlouisfed.org/fred/series/observations"
LIMITE = 100_000


def extraire(identifiant: str, debut: date | None, cle: str) -> list[tuple[str, str]]:
    """Observations (date, valeur brute) à partir de ``debut`` ; FRED note « . » une valeur manquante."""
    lignes: list[tuple[str, str]] = []
    decalage = 0
    while True:
        parametres = {"series_id": identifiant, "api_key": cle, "file_type": "json",
                      "sort_order": "asc", "limit": LIMITE, "offset": decalage}
        if debut is not None:
            parametres["observation_start"] = debut.isoformat()
        reponse = lire_json(ADRESSE + "?" + urllib.parse.urlencode(parametres), "FRED")
        observations = reponse.get("observations") if isinstance(reponse, dict) else None
        if not isinstance(observations, list):
            raise ErreurSerie(f"Réponse FRED sans observations pour {identifiant}.")
        for observation in observations:
            if not isinstance(observation, dict):
                raise ErreurSerie(f"Observation FRED mal formée pour {identifiant}.")
            lignes.append((observation.get("date"), observation.get("value")))
        decalage += len(observations)
        total = reponse.get("count", decalage)
        if not observations or decalage >= int(total):
            return lignes
