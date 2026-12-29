package fr.insa.energyrisk.modele.domaine.couverture;

import fr.insa.energyrisk.modele.domaine.marche.ProduitPhysique;

/**
 * Risque de base d'un produit : écart type (en dollars, par période de la fréquence choisie) de la
 * variation de valeur de ce produit couvert seul par la stratégie ; {@code ecartTypeNonCouvert} sert
 * de référence.
 */
public record RisqueBase(ProduitPhysique produit, double ecartTypeResiduel, double ecartTypeNonCouvert) {
}
