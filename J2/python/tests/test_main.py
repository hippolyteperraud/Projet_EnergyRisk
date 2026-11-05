"""Protocole Java -- Python : un seul résumé JSON, code de sortie 0, base créée."""
import json
import sqlite3
from contextlib import closing

import pytest

from energyrisk import base
from energyrisk.__main__ import main
from energyrisk.erreurs import ErreurMetier

pytestmark = pytest.mark.integration

TABLES = {"serie", "prix", "variation", "journal", "position", "parametre", "echange_ia", "verification"}


def lancer(capsys, *arguments):
    code = main(list(arguments))
    sortie = capsys.readouterr().out.strip().splitlines()
    assert code == 0
    assert len(sortie) == 1, "un seul résumé JSON sur la sortie standard"
    return json.loads(sortie[0])


def tables(chemin):
    with closing(sqlite3.connect(chemin)) as connexion:
        lignes = connexion.execute("SELECT name FROM sqlite_master WHERE type = 'table'")
        return {nom for (nom,) in lignes}


def test_maj_cree_la_base(tmp_path, capsys):
    chemin = tmp_path / "data" / "energyrisk.db"
    resume = lancer(capsys, "maj", "--base", str(chemin))
    assert resume["version"] == 1 and resume["commande"] == "maj"
    assert resume["ok"] is True and resume["series"] == []
    assert TABLES <= tables(chemin)


def test_maj_est_idempotente(tmp_path, capsys):
    chemin = tmp_path / "energyrisk.db"
    lancer(capsys, "maj", "--base", str(chemin))
    assert lancer(capsys, "maj", "--base", str(chemin))["ok"] is True


def test_base_en_mode_wal(tmp_path, capsys):
    chemin = tmp_path / "energyrisk.db"
    lancer(capsys, "maj", "--base", str(chemin))
    with closing(sqlite3.connect(chemin)) as connexion:
        assert connexion.execute("PRAGMA journal_mode").fetchone()[0] == "wal"


def test_erreur_metier_respecte_le_protocole(tmp_path, capsys, monkeypatch):
    def panne(chemin):
        raise ErreurMetier("BASE_INDISPONIBLE", "Base indisponible.")

    monkeypatch.setattr(base, "initialiser", panne)
    resume = lancer(capsys, "maj", "--base", str(tmp_path / "energyrisk.db"))
    assert resume["ok"] is False
    assert resume["erreur"] == "BASE_INDISPONIBLE" and resume["message"]
