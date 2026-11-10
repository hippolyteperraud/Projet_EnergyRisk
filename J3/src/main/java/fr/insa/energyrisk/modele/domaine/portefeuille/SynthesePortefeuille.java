package fr.insa.energyrisk.modele.domaine.portefeuille;

import java.util.List;

/** Positions valorisées et totaux de l'écran principal (EF-P2) ; un total vaut NaN s'il manque un prix. */
public record SynthesePortefeuille(List<LignePosition> lignes, double totalPhysique, double totalCouverture) {

    public SynthesePortefeuille {
        lignes = List.copyOf(lignes);
    }

    public double totalNet() {
        return totalPhysique + totalCouverture;
    }
}
