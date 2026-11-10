"""Cours des contrats après la fin de la publication de l'EIA : Yahoo Finance (document 3, D19).

Source non officielle, sans clé et sans garantie de durée, pour un usage personnel et d'étude : seulement le
contrat le plus proche (CL=F, HO=F, RB=F, NG=F), le contrat 2 d'une échéance passée n'étant plus disponible.
Ses cours coïncident avec ceux de l'EIA sur leur période commune, et il change de contrat le même jour
que le calendrier NYMEX de variations.echeances.
"""
import urllib.parse
from datetime import date, datetime, timezone

from energyrisk.erreurs import ErreurMetier, ErreurSerie
from energyrisk.sources.http import lire_json

ADRESSE = "https://query1.finance.yahoo.com/v8/finance/chart/{symbole}"
ENTETES = {"User-Agent": "EnergyRisk/1.0 (projet etudiant INSA Rouen)"}


def _secondes(jour: date) -> int:
    return int(datetime(jour.year, jour.month, jour.day, tzinfo=timezone.utc).timestamp())


def extraire(code: str, debut: date, fin: date) -> list[tuple[str, object]]:
    """Cours quotidiens (date, valeur brute) du contrat ``code`` entre ``debut`` et ``fin``.

    Yahoo date un cours de 0 h à New York, soit 4 h ou 5 h UTC selon la saison : la date UTC est donc
    toujours la date de cotation (le décalage horaire de sa réponse, lui, ne vaut que pour la saison en cours).
    Toute panne de Yahoo est une erreur de série : elle ne doit pas arrêter la mise à jour de FRED et de l'EIA.
    """
    parametres = {"period1": _secondes(debut), "period2": _secondes(fin), "interval": "1d"}
    adresse = (ADRESSE.format(symbole=urllib.parse.quote(code + "=F", safe="="))
               + "?" + urllib.parse.urlencode(parametres))
    try:
        reponse = lire_json(adresse, "Yahoo Finance", ENTETES)
    except ErreurMetier as erreur:
        raise ErreurSerie(f"Yahoo Finance indisponible ({erreur.code}).") from None
    try:
        resultat = reponse["chart"]["result"][0]
        temps = resultat.get("timestamp") or []
        cours = resultat["indicators"]["quote"][0].get("close") or [] if temps else []
    except (KeyError, IndexError, TypeError, AttributeError):
        raise ErreurSerie(f"Réponse Yahoo Finance sans données pour {code}.") from None
    if len(temps) != len(cours):
        raise ErreurSerie(f"Réponse Yahoo Finance incohérente pour {code}.")
    return [(datetime.fromtimestamp(t, timezone.utc).date().isoformat(), valeur) for t, valeur in zip(temps, cours)]
