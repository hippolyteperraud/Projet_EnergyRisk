"""Protocole Java -- Python : un seul résumé JSON, code de sortie 0, base créée."""
import json
import sqlite3
from contextlib import closing

import pytest

from energyrisk.__main__ import main
from energyrisk.sources import http
from tests.api_simulee import ApiSimulee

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


@pytest.fixture
def cles(monkeypatch):
    monkeypatch.setenv("FRED_API_KEY", "cle-fred")
    monkeypatch.setenv("EIA_API_KEY", "cle-eia")
    monkeypatch.setattr(http, "ouvrir", ApiSimulee())


def test_maj_renvoie_le_resume(tmp_path, capsys, cles):
    chemin = tmp_path / "data" / "energyrisk.db"
    resume = lancer(capsys, "maj", "--base", str(chemin))
    assert resume["version"] == 1 and resume["commande"] == "maj"
    assert resume["ok"] is True and len(resume["series"]) == 17 + 4
    assert {"code", "source", "ajoutees", "ecartees", "dernier"} <= set(resume["series"][0])
    assert TABLES <= tables(chemin)


def test_cle_absente_est_une_erreur_metier(tmp_path, capsys, monkeypatch):
    monkeypatch.delenv("FRED_API_KEY", raising=False)
    chemin = tmp_path / "energyrisk.db"
    resume = lancer(capsys, "maj", "--base", str(chemin))
    assert resume["ok"] is False and resume["erreur"] == "CLE_ABSENTE"
    assert TABLES <= tables(chemin)   # la base est créée, sans donnée


def test_base_en_mode_wal(tmp_path, capsys, cles):
    chemin = tmp_path / "energyrisk.db"
    lancer(capsys, "maj", "--base", str(chemin))
    with closing(sqlite3.connect(chemin)) as connexion:
        assert connexion.execute("PRAGMA journal_mode").fetchone()[0] == "wal"
