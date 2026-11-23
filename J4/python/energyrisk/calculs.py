"""Calculs de risque et de couverture en NumPy (document 3, « Calculs »).

Implémentation indépendante de celle de Java : elle sert à recouper les calculs Java
(D14, ENF-04 : écart inférieur à 1e-9).
Notations : X, variations (une ligne par date, une colonne par instrument) ; x, expositions en dollars.
"""
from statistics import NormalDist

import numpy as np

NORMALE = NormalDist()


def covariance(variations: np.ndarray) -> np.ndarray:
    """Covariance à moyenne supposée nulle : (1/n) X'X."""
    return variations.T @ variations / variations.shape[0]


def cumulees(variations: np.ndarray, horizon: int) -> np.ndarray:
    """Variations cumulées sur chaque fenêtre de ``horizon`` lignes consécutives."""
    facteurs = 1 + variations
    n = variations.shape[0] - horizon + 1
    return np.array([np.prod(facteurs[k:k + horizon], axis=0) - 1 for k in range(n)])


def risque_historique(x: np.ndarray, variations: np.ndarray, confiance: float, horizon: int) -> dict:
    """VaR (quantile à interpolation linéaire), CVaR et contributions d'Euler à la CVaR."""
    r = cumulees(variations, horizon)
    pertes = -(r @ x)
    var = float(np.quantile(pertes, confiance))
    queue = pertes >= var
    cvar = float(pertes[queue].mean())
    contributions = (-(r[queue] * x)).mean(axis=0)
    return {"var": var, "cvar": cvar, "contributions": contributions.tolist()}


def risque_parametrique(x: np.ndarray, variations: np.ndarray, confiance: float, horizon: int) -> dict:
    sigma = covariance(variations)
    sigma_x = sigma @ x
    variance = float(x @ sigma_x)
    z = NORMALE.inv_cdf(confiance)
    facteur = NORMALE.pdf(z) / (1 - confiance)
    sigma_p = np.sqrt(horizon * variance)
    contributions = np.sqrt(horizon) * facteur * x * sigma_x / np.sqrt(variance) if variance > 0 else 0 * x
    return {"var": float(z * sigma_p), "cvar": float(sigma_p * facteur), "contributions": contributions.tolist()}


def variance_minimale(sigma: np.ndarray, produits: list[int], contrats: list[int], e: np.ndarray) -> np.ndarray:
    """G* = -Sigma_ff^-1 Sigma_fr E."""
    sigma_ff = sigma[np.ix_(contrats, contrats)]
    sigma_fr = sigma[np.ix_(contrats, produits)]
    return -np.linalg.solve(sigma_ff, sigma_fr @ e)


def efficacite(sigma: np.ndarray, x_couvert: np.ndarray, x_physique: np.ndarray) -> float:
    """1 - x'Sigma x / E'Sigma E."""
    non_couverte = float(x_physique @ sigma @ x_physique)
    return 1 - float(x_couvert @ sigma @ x_couvert) / non_couverte if non_couverte > 0 else 0.0


def recouper(entree: dict) -> dict:
    """Tous les calculs sur un même jeu d'entrée (commande « recoupement »)."""
    variations = np.array(entree["variations"], dtype=float)
    x = np.array(entree["expositions"], dtype=float)
    confiance, horizon = entree["confiance"], entree["horizon"]
    produits, contrats = entree["produits"], entree["contrats"]
    sigma = covariance(variations)
    return {
        "covariance": sigma.tolist(),
        "historique": risque_historique(x, variations, confiance, horizon),
        "parametrique": risque_parametrique(x, variations, confiance, horizon),
        "variance_minimale": variance_minimale(sigma, produits, contrats, x[produits]).tolist(),
    }
