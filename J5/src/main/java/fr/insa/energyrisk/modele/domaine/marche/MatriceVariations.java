package fr.insa.energyrisk.modele.domaine.marche;

import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.math3.linear.Array2DRowRealMatrix;
import org.apache.commons.math3.linear.RealMatrix;

/** Variations simples de plusieurs instruments sur des dates communes (une ligne par date). */
public class MatriceVariations {

    private final List<LocalDate> dates;
    private final List<Instrument> instruments;
    private final double[][] valeurs;
    private final Frequence frequence;

    public MatriceVariations(List<LocalDate> dates, List<Instrument> instruments, double[][] valeurs,
                             Frequence frequence) {
        if (valeurs.length != dates.size()) {
            throw new IllegalArgumentException("une ligne de valeurs par date");
        }
        for (double[] ligne : valeurs) {
            if (ligne.length != instruments.size()) {
                throw new IllegalArgumentException("une colonne par instrument");
            }
        }
        this.dates = List.copyOf(dates);
        this.instruments = List.copyOf(instruments);
        this.valeurs = copie(valeurs);
        this.frequence = frequence;
    }

    public int nombreObservations() {
        return dates.size();
    }

    public LocalDate debut() {
        return dates.isEmpty() ? null : dates.get(0);
    }

    public LocalDate fin() {
        return dates.isEmpty() ? null : dates.get(dates.size() - 1);
    }

    public List<LocalDate> dates() {
        return dates;
    }

    public List<Instrument> instruments() {
        return instruments;
    }

    public Frequence frequence() {
        return frequence;
    }

    public double[] colonne(Instrument instrument) {
        int j = indice(instrument);
        double[] colonne = new double[valeurs.length];
        for (int t = 0; t < valeurs.length; t++) {
            colonne[t] = valeurs[t][j];
        }
        return colonne;
    }

    /** Variations cumulées sur chaque fenêtre de {@code horizon} dates consécutives, datées de leur fin. */
    public MatriceVariations cumulees(int horizon) {
        if (horizon < 1) {
            throw new IllegalArgumentException("horizon >= 1");
        }
        int n = Math.max(0, valeurs.length - horizon + 1);
        double[][] cumul = new double[n][instruments.size()];
        List<LocalDate> fins = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            for (int j = 0; j < instruments.size(); j++) {
                double facteur = 1.0;
                for (int t = k; t < k + horizon; t++) {
                    facteur *= 1 + valeurs[t][j];
                }
                cumul[k][j] = facteur - 1;
            }
            fins.add(dates.get(k + horizon - 1));
        }
        return new MatriceVariations(fins, instruments, cumul, frequence);
    }

    /** Covariance à moyenne supposée nulle (document 3, « Calculs ») : (1/n) somme des r r'. */
    public Covariance covariance() {
        int n = valeurs.length;
        if (n == 0) {
            throw new IllegalStateException("aucune observation");
        }
        RealMatrix x = new Array2DRowRealMatrix(valeurs, false);
        return new Covariance(instruments, x.transpose().multiply(x).scalarMultiply(1.0 / n));
    }

    private int indice(Instrument instrument) {
        int j = instruments.indexOf(instrument);
        if (j < 0) {
            throw new IllegalArgumentException("instrument absent de la matrice : " + instrument);
        }
        return j;
    }

    private static double[][] copie(double[][] source) {
        double[][] resultat = new double[source.length][];
        for (int i = 0; i < source.length; i++) {
            resultat[i] = source[i].clone();
        }
        return resultat;
    }
}
