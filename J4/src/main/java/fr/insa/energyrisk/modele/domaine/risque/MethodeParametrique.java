package fr.insa.energyrisk.modele.domaine.risque;

import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.math3.distribution.NormalDistribution;
import org.apache.commons.math3.linear.ArrayRealVector;
import org.apache.commons.math3.linear.RealVector;

/**
 * Méthode paramétrique, loi normale de moyenne nulle (document 3, D11) :
 * sigma_p = racine(h x'Sigma x) ; VaR = z sigma_p ; CVaR = sigma_p phi(z) / (1 - alpha) ;
 * contributions d'Euler C_m = racine(h) phi(z)/(1-alpha) x_m (Sigma x)_m / racine(x'Sigma x).
 */
public class MethodeParametrique implements MethodeRisque {

    private static final NormalDistribution NORMALE = new NormalDistribution(0, 1);

    @Override
    public String nom() {
        return "Paramétrique";
    }

    @Override
    public ResultatRisque calculer(Expositions x, MatriceVariations variations, ParametresRisque p) {
        Covariance sigma = variations.covariance();
        List<Instrument> instruments = sigma.instruments();
        RealVector vecteur = new ArrayRealVector(x.vecteur(instruments), false);
        RealVector sigmaX = sigma.bloc(instruments, instruments).operate(vecteur);
        double variance = vecteur.dotProduct(sigmaX);
        double z = NORMALE.inverseCumulativeProbability(p.confiance());
        double facteur = NORMALE.density(z) / (1 - p.confiance());
        double sigmaP = Math.sqrt(p.horizonJours() * variance);
        double var = z * sigmaP;
        double cvar = sigmaP * facteur;

        List<Contribution> contributions = new ArrayList<>();
        for (int m = 0; m < instruments.size(); m++) {
            double valeur = variance == 0 ? 0
                    : Math.sqrt(p.horizonJours()) * facteur * vecteur.getEntry(m) * sigmaX.getEntry(m) / Math.sqrt(variance);
            contributions.add(new Contribution(instruments.get(m), valeur, cvar == 0 ? 0 : valeur / cvar));
        }
        return new ResultatRisque(nom(), var, cvar, contributions, new double[0], variations.debut(),
                variations.fin(), variations.nombreObservations());
    }
}
