"""API FRED, EIA et Yahoo simulées, au format de leurs réponses JSON, pour tester le pipeline sans réseau.

Les réponses respectent les paramètres de l'adresse : date de début, pagination, série demandée.
"""
import io
import json
import random
import urllib.error
import urllib.parse
from datetime import date, datetime, timedelta, timezone

from energyrisk import variations
from energyrisk.catalogue import SERIES


def jours_ouvres(debut: date, fin: date) -> list[date]:
    jours, jour = [], debut
    while jour <= fin:
        if jour.weekday() < 5:
            jours.append(jour)
        jour += timedelta(days=1)
    return jours


def donnees_par_defaut(fin: date = date(2020, 6, 30), graine: int = 7) -> dict[str, list[tuple[date, object]]]:
    """Prix de 2020-01-02 à ``fin`` pour les 17 séries, par identifiant d'API (marches aléatoires à graine fixe).

    Spot : un facteur commun (pétrole) et un bruit propre à chaque produit ; WTI négatif le 2020-04-20
    et une valeur manquante (« . ») le 2020-03-10.
    Contrats : le contrat 1 suit le spot de son produit de valorisation, plus un écart qui augmente
    de 1 $ à chaque échéance ; le contrat 2 vaut le contrat 1 plus 1 $ (le nouveau contrat 1 prend
    donc le niveau de l'ancien contrat 2).
    """
    hasard = random.Random(graine)
    jours = jours_ouvres(date(2020, 1, 2), fin)
    commun = [hasard.gauss(0, 0.015) for _ in jours]
    donnees: dict[str, list[tuple[date, object]]] = {}
    niveaux: dict[str, list[float]] = {}
    for rang, serie in enumerate(s for s in SERIES if s.source == "FRED"):
        niveau, lignes = 40.0 + 5 * rang, []
        for i, jour in enumerate(jours):
            niveau *= 1 + 0.9 * commun[i] + hasard.gauss(0, 0.006)
            lignes.append((jour, round(niveau, 4)))
        niveaux[serie.code] = [v for _, v in lignes]
        if serie.code == "WTI":
            lignes = [(j, -36.98 if j == date(2020, 4, 20) else ("." if j == date(2020, 3, 10) else v))
                      for j, v in lignes]
        donnees[serie.identifiant] = lignes
    for contrat in ("CL", "HO", "RB", "NG"):
        serie_1 = next(s for s in SERIES if s.code == contrat)
        serie_2 = next(s for s in SERIES if s.code == contrat + "2")
        fins = variations.echeances(contrat, jours)
        decalage, c1, c2 = 0.0, [], []
        for i, jour in enumerate(jours):
            niveau = niveaux[serie_1.valorisation][i] + decalage
            c1.append((jour, round(niveau, 4)))
            c2.append((jour, round(niveau + 1, 4)))
            if jour in fins:
                decalage += 1
        donnees[serie_1.identifiant] = c1
        donnees[serie_2.identifiant] = c2
        donnees[contrat + "=F"] = list(c1)   # Yahoo : les mêmes cours que l'EIA
    return donnees


class Reponse(io.BytesIO):
    def __enter__(self):
        return self

    def __exit__(self, *erreur):
        self.close()


class ApiSimulee:
    """Remplace urllib.request.urlopen ; enregistre les adresses demandées."""

    def __init__(self, donnees=None, corrompues=(), panne=False, cle_refusee=False, yahoo_en_panne=False):
        self.donnees = donnees if donnees is not None else donnees_par_defaut()
        self.corrompues = set(corrompues)
        self.panne = panne
        self.cle_refusee = cle_refusee
        self.yahoo_en_panne = yahoo_en_panne
        self.adresses: list[str] = []
        self.entetes: dict[str, str] = {}

    def __call__(self, adresse, timeout=None):
        if not isinstance(adresse, str):   # urllib.request.Request
            self.entetes = dict(adresse.header_items())
            adresse = adresse.full_url
        self.adresses.append(adresse)
        if self.panne:
            raise urllib.error.URLError("réseau indisponible")
        partie = urllib.parse.urlsplit(adresse)
        parametres = urllib.parse.parse_qs(partie.query)
        if self.cle_refusee:
            raise urllib.error.HTTPError(adresse, 403, "Forbidden", {}, io.BytesIO(b"API_KEY_INVALID"))
        if "yahoo" in partie.netloc:
            if self.yahoo_en_panne:
                raise urllib.error.HTTPError(adresse, 429, "Too Many Requests", {}, io.BytesIO(b""))
            symbole = urllib.parse.unquote(partie.path.rsplit("/", 1)[-1])
            return Reponse(json.dumps(self._yahoo(symbole, parametres)).encode())
        if "stlouisfed" in partie.netloc:
            return Reponse(json.dumps(self._fred(parametres)).encode())
        return Reponse(json.dumps(self._eia(parametres)).encode())

    def _lignes(self, identifiant, debut):
        if identifiant in self.corrompues:
            return None
        lignes = self.donnees.get(identifiant, [])
        return [(j, v) for j, v in lignes if debut is None or j >= date.fromisoformat(debut)]

    def _yahoo(self, symbole, p):
        """Comme le vrai service : cours datés de 0 h à New York, séance du jour comprise (period2 n'est pas stricte)."""
        if symbole in self.corrompues:
            return {"chart": {"result": None, "error": {"code": "Not Found"}}}
        debut = datetime.fromtimestamp(int(p["period1"][0]), timezone.utc).date()
        lignes = [(j, v) for j, v in self.donnees.get(symbole, []) if j >= debut]
        return {"chart": {"error": None, "result": [{
            "meta": {"symbol": symbole, "gmtoffset": -18000},
            "timestamp": [int(datetime(j.year, j.month, j.day, 4 if 3 <= j.month <= 10 else 5,
                                       tzinfo=timezone.utc).timestamp()) for j, _ in lignes],
            "indicators": {"quote": [{"close": [None if isinstance(v, str) else v for _, v in lignes]}]}}]}}

    def _fred(self, p):
        identifiant = p["series_id"][0]
        lignes = self._lignes(identifiant, p.get("observation_start", [None])[0])
        if lignes is None:
            return {"error_code": 500, "message": "réponse tronquée"}
        decalage, limite = int(p["offset"][0]), int(p["limit"][0])
        page = lignes[decalage:decalage + limite]
        return {"count": len(lignes), "offset": decalage, "limit": limite,
                "observations": [{"realtime_start": "2026-10-30", "date": j.isoformat(), "value": str(v)}
                                 for j, v in page]}

    def _eia(self, p):
        identifiant = p["facets[series][]"][0]
        lignes = self._lignes(identifiant, p.get("start", [None])[0])
        if lignes is None:
            return {"response": {"total": "?", "data": "illisible"}}
        decalage, longueur = int(p["offset"][0]), int(p["length"][0])
        page = lignes[decalage:decalage + longueur]
        return {"response": {"total": str(len(lignes)), "dateFormat": "YYYY-MM-DD", "frequency": "daily",
                             "data": [{"period": j.isoformat(), "series": identifiant,
                                       "series-description": "simulée", "value": v, "units": "$/BBL"}
                                      for j, v in page]}}
