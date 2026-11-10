"""Accès à la base SQLite partagée avec Java."""
import sqlite3
from datetime import date
from pathlib import Path

from energyrisk.catalogue import SERIES
from energyrisk.variations import Variation

# Schéma unique, partagé avec Java : <projet>/sql/schema.sql
SCHEMA = Path(__file__).resolve().parents[2] / "sql" / "schema.sql"


def ouvrir(chemin: Path) -> sqlite3.Connection:
    """Ouvre la base (créée si besoin), en mode WAL, avec les clés étrangères actives."""
    chemin.parent.mkdir(parents=True, exist_ok=True)
    connexion = sqlite3.connect(chemin, timeout=30)
    connexion.execute("PRAGMA journal_mode=WAL")
    connexion.execute("PRAGMA foreign_keys=ON")
    return connexion


def initialiser(chemin: Path) -> None:
    """Applique schema.sql ; sans effet sur une base déjà créée."""
    connexion = ouvrir(chemin)
    try:
        connexion.executescript(SCHEMA.read_text(encoding="utf-8"))
    finally:
        connexion.close()


def ecrire_catalogue(connexion: sqlite3.Connection) -> None:
    """Écrit ou met à jour les 17 séries (sans supprimer de ligne : les prix y font référence)."""
    connexion.executemany(
        """INSERT INTO serie (code, libelle, source, identifiant, unite, role, taille, valorisation, famille)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
           ON CONFLICT (code) DO UPDATE SET libelle = excluded.libelle, source = excluded.source,
             identifiant = excluded.identifiant, unite = excluded.unite, role = excluded.role,
             taille = excluded.taille, valorisation = excluded.valorisation, famille = excluded.famille""",
        [(s.code, s.libelle, s.source, s.identifiant, s.unite, s.role, s.taille, s.valorisation, s.famille)
         for s in SERIES])


def dernieres_dates(connexion: sqlite3.Connection) -> dict[str, date]:
    lignes = connexion.execute("SELECT code, MAX(date) FROM prix GROUP BY code")
    return {code: date.fromisoformat(jour) for code, jour in lignes}


def prix(connexion: sqlite3.Connection, code: str) -> list[tuple[date, float]]:
    lignes = connexion.execute("SELECT date, valeur FROM prix WHERE code = ? ORDER BY date", (code,))
    return [(date.fromisoformat(jour), valeur) for jour, valeur in lignes]


def ajouter_prix(connexion: sqlite3.Connection, code: str, lignes: list[tuple[date, float]]) -> None:
    connexion.executemany("INSERT INTO prix (code, date, valeur) VALUES (?, ?, ?)",
                          [(code, jour.isoformat(), valeur) for jour, valeur in lignes])


def dernieres_dates_yahoo(connexion: sqlite3.Connection) -> dict[str, date]:
    lignes = connexion.execute("SELECT code, MAX(date) FROM prix_yahoo GROUP BY code")
    return {code: date.fromisoformat(jour) for code, jour in lignes}


def ajouter_prix_yahoo(connexion: sqlite3.Connection, code: str, lignes: list[tuple[date, float]]) -> None:
    connexion.executemany("INSERT INTO prix_yahoo (code, date, valeur) VALUES (?, ?, ?)",
                          [(code, jour.isoformat(), valeur) for jour, valeur in lignes])


def prix_contrat(connexion: sqlite3.Connection, code: str) -> list[tuple[date, float]]:
    """Prix du contrat 1 : ceux de l'EIA, prolongés par ceux de Yahoo après leur dernière date."""
    officiels = prix(connexion, code)
    fin = officiels[-1][0].isoformat() if officiels else ""
    lignes = connexion.execute("SELECT date, valeur FROM prix_yahoo WHERE code = ? AND date > ? ORDER BY date",
                               (code, fin))
    return officiels + [(date.fromisoformat(jour), valeur) for jour, valeur in lignes]


def remplacer_variations(connexion: sqlite3.Connection, code: str,
                         quotidiennes: list[Variation], hebdomadaires: list[Variation]) -> None:
    connexion.execute("DELETE FROM variation WHERE code = ?", (code,))
    for frequence, variations in (("QUOTIDIENNE", quotidiennes), ("HEBDOMADAIRE", hebdomadaires)):
        connexion.executemany(
            "INSERT INTO variation (code, date, frequence, valeur, echeance) VALUES (?, ?, ?, ?, ?)",
            [(code, v.date.isoformat(), frequence, v.valeur, int(v.echeance)) for v in variations])


def journaliser(connexion: sqlite3.Connection, debut: str, fin: str, source: str, code: str | None,
                ajoutees: int, ecartees: int, statut: str, message: str) -> None:
    connexion.execute(
        """INSERT INTO journal (debut, fin, source, code, ajoutees, ecartees, statut, message)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
        (debut, fin, source, code, ajoutees, ecartees, statut, message))
