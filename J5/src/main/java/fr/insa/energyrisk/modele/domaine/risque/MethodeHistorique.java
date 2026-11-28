package fr.insa.energyrisk.modele.domaine.risque;

import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Méthode historique (document 3, D11) : pour chaque fenêtre de h jours consécutifs, perte
 * L_k = -x'R_k ; VaR = quantile d'ordre alpha des pertes (interpolation linéaire, comme
 * numpy.quantile) ; CVaR = moyenne des pertes supérieures ou égales à la VaR.
 */
public class MethodeHistorique implements MethodeRisque {

    @Override
    public String nom() {
        return "Historique";
    }

    @Override
    public ResultatRisque calculer(Expositions x, MatriceVariations variations, ParametresRisque p) {
        MatriceVariations cumulees = variations.cumulees(p.horizonJours());
        List<Instrument> instruments = cumulees.instruments();
        int n = cumulees.nombreObservations();
        if (n == 0) {
            throw new IllegalArgumentException("aucune fenêtre de " + p.horizonJours() + " jours");
        }
        double[] expositions = x.vecteur(instruments);
        double[][] colonnes = instruments.stream().map(cumulees::colonne).toArray(double[][]::new);
        double[] pertes = new double[n];
        for (int k = 0; k < n; k++) {
            for (int m = 0; m < instruments.size(); m++) {
                pertes[k] -= expositions[m] * colonnes[m][k];
            }
        }
        double var = quantile(pertes, p.confiance());

        double cvar = 0;
        double[] contributions = new double[instruments.size()];
        int queue = 0;
        for (int k = 0; k < n; k++) {
            if (pertes[k] >= var) {
                queue++;
                cvar += pertes[k];
                for (int m = 0; m < instruments.size(); m++) {
                    contributions[m] -= expositions[m] * colonnes[m][k];
                }
            }
        }
        cvar /= queue;
        List<Contribution> liste = new ArrayList<>();
        for (int m = 0; m < instruments.size(); m++) {
            double valeur = contributions[m] / queue;
            liste.add(new Contribution(instruments.get(m), valeur, cvar == 0 ? 0 : valeur / cvar));
        }
        return new ResultatRisque(nom(), var, cvar, liste, pertes, variations.debut(), variations.fin(),
                variations.nombreObservations());
    }

    /** Quantile empirique à interpolation linéaire (type 7 de Hyndman et Fan, défaut de NumPy). */
    static double quantile(double[] valeurs, double ordre) {
        double[] tri = valeurs.clone();
        Arrays.sort(tri);
        double position = (tri.length - 1) * ordre;
        int bas = (int) Math.floor(position);
        int haut = Math.min(bas + 1, tri.length - 1);
        return tri[bas] + (position - bas) * (tri[haut] - tri[bas]);
    }
}
