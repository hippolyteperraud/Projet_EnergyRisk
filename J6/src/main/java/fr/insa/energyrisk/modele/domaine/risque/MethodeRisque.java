package fr.insa.energyrisk.modele.domaine.risque;

import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;

/** Méthode de calcul de la VaR et de la CVaR (patron Stratégie, D3). */
public interface MethodeRisque {

    String nom();

    /**
     * @param x          expositions en dollars (physique et couverture)
     * @param variations variations quotidiennes des instruments exposés, sur la fenêtre de risque
     */
    ResultatRisque calculer(Expositions x, MatriceVariations variations, ParametresRisque p);
}
