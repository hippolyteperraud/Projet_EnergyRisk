package fr.insa.energyrisk.modele.domaine.couverture;

import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.marche.ProduitPhysique;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Traduit une stratégie en nombres entiers de contrats, puis mesure l'efficacité après arrondi
 * et le risque de base de chaque produit (document 3, D12).
 */
public class EvaluateurCouverture {

    public PropositionCouverture evaluer(StrategieCouverture s, Expositions physique, List<ContratATerme> contrats,
                                         Covariance cov, PrixCourants prix) {
        List<Position> positions = arrondir(s.expositionsCibles(physique, contrats, cov), prix);
        Expositions couverture = expositions(positions, prix);
        return new PropositionCouverture(s.nom(), positions, efficacite(physique, couverture, cov),
                risqueBase(s, physique, contrats, cov));
    }

    /** 1 - x'Sigma x / E'Sigma_rr E, avec x = (E, G) ; 0 sans exposition physique risquée. */
    public double efficacite(Expositions physique, Expositions couverture, Covariance cov) {
        double nonCouverte = cov.formeQuadratique(physique);
        return nonCouverte == 0 ? 0 : 1 - cov.formeQuadratique(physique.plus(couverture)) / nonCouverte;
    }

    /** n_j = arrondi(G_j / (k_j F_j)) ; les contrats arrondis à zéro sont omis. */
    private List<Position> arrondir(Expositions cibles, PrixCourants prix) {
        List<Position> positions = new ArrayList<>();
        for (Instrument instrument : cibles.instruments()) {
            ContratATerme contrat = (ContratATerme) instrument;
            long nombre = Math.round(cibles.valeur(contrat) / (contrat.multiplicateur() * prix.prix(contrat)));
            if (nombre != 0) {
                positions.add(new Position(0, contrat, nombre));
            }
        }
        return positions;
    }

    /** Pour chaque produit couvert seul par la stratégie (sans arrondi) : écart type résiduel. */
    private List<RisqueBase> risqueBase(StrategieCouverture s, Expositions physique, List<ContratATerme> contrats,
                                        Covariance cov) {
        List<RisqueBase> resultat = new ArrayList<>();
        for (Instrument instrument : physique.instruments()) {
            if (instrument instanceof ProduitPhysique produit) {
                Expositions seul = new Expositions(Map.of(produit, physique.valeur(produit)));
                Expositions couvert = seul.plus(s.expositionsCibles(seul, contrats, cov));
                resultat.add(new RisqueBase(produit, Math.sqrt(Math.max(0, cov.formeQuadratique(couvert))),
                        Math.sqrt(cov.formeQuadratique(seul))));
            }
        }
        return resultat;
    }

    private static Expositions expositions(List<Position> positions, PrixCourants prix) {
        Map<Instrument, Double> valeurs = new LinkedHashMap<>();
        positions.forEach(p -> valeurs.merge(p.getInstrument(), p.exposition(prix), Double::sum));
        return new Expositions(valeurs);
    }
}
