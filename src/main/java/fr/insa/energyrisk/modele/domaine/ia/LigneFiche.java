package fr.insa.energyrisk.modele.domaine.ia;

/** Ce que l'IA sait d'une position : instrument, type, quantité signée, taille (1 pour un produit) et prix par unité. */
public record LigneFiche(String instrument, String libelle, boolean contrat, double quantite, String unite,
                         double taille, double prix) {

    /** Quantité x taille x prix, en dollars : calculée ici, jamais transmise à l'IA. */
    public double exposition() {
        return quantite * taille * prix;
    }
}
