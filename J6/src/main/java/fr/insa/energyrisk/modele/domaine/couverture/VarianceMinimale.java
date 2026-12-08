package fr.insa.energyrisk.modele.domaine.couverture;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.math3.linear.ArrayRealVector;
import org.apache.commons.math3.linear.RealMatrix;
import org.apache.commons.math3.linear.RealVector;
import org.apache.commons.math3.linear.SingularValueDecomposition;

/** Variance minimale à plusieurs contrats (D12) : G* = -Sigma_ff^-1 Sigma_fr E. */
public class VarianceMinimale implements StrategieCouverture {

    /** Au-delà, la matrice des contrats est jugée presque singulière (contrats trop corrélés). */
    static final double CONDITIONNEMENT_MAX = 1e8;

    @Override
    public String nom() {
        return "Variance minimale";
    }

    @Override
    public Expositions expositionsCibles(Expositions physique, List<ContratATerme> contrats, Covariance cov) {
        List<Instrument> produits = physique.instruments();
        List<Instrument> lesContrats = new ArrayList<>(contrats);
        RealMatrix sigmaFF = cov.bloc(lesContrats, lesContrats);
        SingularValueDecomposition svd = new SingularValueDecomposition(sigmaFF);
        if (svd.getRank() < contrats.size() || svd.getConditionNumber() > CONDITIONNEMENT_MAX) {
            throw new ExceptionMetier("MATRICE_SINGULIERE",
                    "Contrats trop corrélés entre eux pour la variance minimale : retirez-en un.");
        }
        RealVector e = new ArrayRealVector(physique.vecteur(produits), false);
        RealVector g = svd.getSolver().solve(cov.bloc(lesContrats, produits).operate(e)).mapMultiply(-1);
        Map<Instrument, Double> cibles = new LinkedHashMap<>();
        for (int j = 0; j < contrats.size(); j++) {
            cibles.put(contrats.get(j), g.getEntry(j));
        }
        return new Expositions(cibles);
    }
}
