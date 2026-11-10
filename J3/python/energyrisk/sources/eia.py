"""Extraction des prix des contrats à terme depuis l'API EIA v2 (https://www.eia.gov/opendata/)."""
import urllib.parse
from datetime import date

from energyrisk.erreurs import ErreurSerie
from energyrisk.sources.http import lire_json

ADRESSE = "https://api.eia.gov/v2/{route}/data/"
LONGUEUR = 5000  # maximum par page de l'API


def extraire(route: str, identifiant: str, debut: date | None, cle: str) -> list[tuple[str, str]]:
    """Prix quotidiens (date, valeur brute) de la série ``identifiant`` à partir de ``debut``."""
    lignes: list[tuple[str, str]] = []
    decalage = 0
    while True:
        parametres = [("api_key", cle), ("frequency", "daily"), ("data[0]", "value"),
                      ("facets[series][]", identifiant),
                      ("sort[0][column]", "period"), ("sort[0][direction]", "asc"),
                      ("offset", decalage), ("length", LONGUEUR)]
        if debut is not None:
            parametres.append(("start", debut.isoformat()))
        reponse = lire_json(ADRESSE.format(route=route) + "?" + urllib.parse.urlencode(parametres), "EIA")
        corps = reponse.get("response") if isinstance(reponse, dict) else None
        donnees = corps.get("data") if isinstance(corps, dict) else None
        if not isinstance(donnees, list):
            raise ErreurSerie(f"Réponse EIA sans données pour {identifiant}.")
        for ligne in donnees:
            if not isinstance(ligne, dict):
                raise ErreurSerie(f"Ligne EIA mal formée pour {identifiant}.")
            if ligne.get("series", identifiant) != identifiant:
                raise ErreurSerie(f"Réponse EIA pour une autre série que {identifiant}.")
            lignes.append((ligne.get("period"), ligne.get("value")))
        decalage += len(donnees)
        try:
            total = int(corps.get("total", decalage))
        except (TypeError, ValueError):
            raise ErreurSerie(f"Total EIA illisible pour {identifiant}.") from None
        if not donnees or decalage >= total:
            return lignes
