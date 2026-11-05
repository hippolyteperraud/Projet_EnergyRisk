"""Accès à la base SQLite partagée avec Java."""
import sqlite3
from pathlib import Path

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
