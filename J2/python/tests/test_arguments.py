"""Ligne de commande du module : python -m energyrisk maj --base <chemin>."""
from pathlib import Path

import pytest

from energyrisk.__main__ import lecteur_arguments


def test_commande_maj():
    options = lecteur_arguments().parse_args(["maj", "--base", "data/energyrisk.db"])
    assert options.commande == "maj" and options.base == Path("data/energyrisk.db")


@pytest.mark.parametrize("arguments", [[], ["maj"], ["inconnue", "--base", "b.db"], ["maj", "--base"]])
def test_arguments_invalides(arguments):
    with pytest.raises(SystemExit):
        lecteur_arguments().parse_args(arguments)
