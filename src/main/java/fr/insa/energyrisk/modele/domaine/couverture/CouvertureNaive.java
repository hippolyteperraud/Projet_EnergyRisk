package fr.insa.energyrisk.modele.domaine.couverture;

import fr.insa.energyrisk.modele.domaine.marche.CatalogueInstruments;
import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.ProduitPhysique;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Couverture naïve : exposition opposée de même montant sur le contrat de la famille de chaque
 * produit ; un produit dont le contrat de famille n'est pas autorisé reste découvert. Le catalogue
 * est relu à chaque calcul : il peut être complété par une mise à jour des données.
 */
public class CouvertureNaive implements StrategieCouverture {

    private final Supplier<CatalogueInstruments> catalogue;

    public CouvertureNaive(Supplier<CatalogueInstruments> catalogue) {
        this.catalogue = catalogue;
    }

    @Override
    public String nom() {
        return "Naïve";
    }

    @Override
    public Expositions expositionsCibles(Expositions physique, List<ContratATerme> contrats, Covariance cov) {
        Map<Instrument, Double> cibles = new LinkedHashMap<>();
        CatalogueInstruments familles = catalogue.get();
        for (Instrument instrument : physique.instruments()) {
            if (instrument instanceof ProduitPhysique produit) {
                ContratATerme contrat = familles.contratDeFamille(produit);
                if (contrats.contains(contrat)) {
                    cibles.merge(contrat, -physique.valeur(produit), Double::sum);
                }
            }
        }
        return new Expositions(cibles);
    }
}
