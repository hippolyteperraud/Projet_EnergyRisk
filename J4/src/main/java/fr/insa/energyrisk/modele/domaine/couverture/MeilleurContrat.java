package fr.insa.energyrisk.modele.domaine.couverture;

import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Meilleur contrat unique : pour chaque produit, le contrat autorisé de plus forte corrélation
 * absolue, avec l'exposition -h* E_i, h* = rho sigma_r / sigma_f ; montants sommés par contrat.
 */
public class MeilleurContrat implements StrategieCouverture {

    @Override
    public String nom() {
        return "Meilleur contrat";
    }

    @Override
    public Expositions expositionsCibles(Expositions physique, List<ContratATerme> contrats, Covariance cov) {
        Map<Instrument, Double> cibles = new LinkedHashMap<>();
        for (Instrument produit : physique.instruments()) {
            ContratATerme meilleur = null;
            double meilleureCorrelation = -1;
            for (ContratATerme contrat : contrats) {
                double correlation = Math.abs(cov.correlation(produit, contrat));
                if (correlation > meilleureCorrelation) {
                    meilleureCorrelation = correlation;
                    meilleur = contrat;
                }
            }
            if (meilleur != null && cov.variance(meilleur) > 0) {
                double ratio = cov.bloc(List.of(produit), List.of(meilleur)).getEntry(0, 0) / cov.variance(meilleur);
                cibles.merge(meilleur, -ratio * physique.valeur(produit), Double::sum);
            }
        }
        return new Expositions(cibles);
    }
}
