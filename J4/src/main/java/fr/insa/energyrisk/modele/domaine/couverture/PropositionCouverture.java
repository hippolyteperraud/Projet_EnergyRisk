package fr.insa.energyrisk.modele.domaine.couverture;

import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.util.List;

/**
 * Couverture proposée par une stratégie, en nombres entiers de contrats ; efficacité après arrondi
 * (1 - variance couverte / variance non couverte) et risque de base de chaque produit.
 */
public record PropositionCouverture(String strategie, List<Position> positions, double efficacite,
                                    List<RisqueBase> risqueBase) {

    public PropositionCouverture {
        positions = List.copyOf(positions);
        risqueBase = List.copyOf(risqueBase);
    }
}
