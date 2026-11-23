"""Calculs NumPy de risque et de couverture, sur des cas à solution connue."""
from statistics import NormalDist

import numpy as np
import pytest

from energyrisk import calculs


def test_covariance_a_moyenne_nulle():
    x = np.array([[0.01, 0.02], [-0.01, 0.0], [0.02, 0.01]])
    assert calculs.covariance(x)[0, 0] == pytest.approx((1e-4 + 1e-4 + 4e-4) / 3)
    assert calculs.covariance(x)[0, 1] == pytest.approx((2e-4 + 0 + 2e-4) / 3)


def test_var_historique_quantile_connu():
    variations = ((np.arange(101) - 50) / 1000).reshape(-1, 1)
    r = calculs.risque_historique(np.array([100.0]), variations, 0.99, 1)
    assert r["var"] == pytest.approx(4.9)
    assert r["cvar"] == pytest.approx(4.95)
    assert sum(r["contributions"]) == pytest.approx(r["cvar"])


def test_cumulees_sur_l_horizon():
    assert calculs.cumulees(np.array([[-0.1], [-0.1], [-0.1]]), 2) == pytest.approx(np.array([[-0.19], [-0.19]]))


def test_var_parametrique_d_un_instrument():
    rng = np.random.default_rng(1)
    variations = 0.02 * rng.standard_normal((500, 1))
    sigma = np.sqrt(calculs.covariance(variations)[0, 0])
    r = calculs.risque_parametrique(np.array([1e6]), variations, 0.99, 4)
    assert r["var"] == pytest.approx(NormalDist().inv_cdf(0.99) * sigma * 2 * 1e6)
    assert sum(r["contributions"]) == pytest.approx(r["cvar"])


def test_variance_minimale_exacte():
    rng = np.random.default_rng(2)
    cl, ho = 0.02 * rng.standard_normal(300), 0.02 * rng.standard_normal(300)
    sigma = calculs.covariance(np.column_stack([0.5 * cl + 0.8 * ho, cl, ho]))
    g = calculs.variance_minimale(sigma, [0], [1, 2], np.array([2.5e6]))
    assert g == pytest.approx([-1.25e6, -2e6])
    x = np.array([2.5e6, *g])
    assert calculs.efficacite(sigma, x, np.array([2.5e6, 0, 0])) == pytest.approx(1.0)
