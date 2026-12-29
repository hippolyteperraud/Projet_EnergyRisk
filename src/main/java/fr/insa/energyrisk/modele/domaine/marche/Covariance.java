package fr.insa.energyrisk.modele.domaine.marche;

import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import java.util.List;
import org.apache.commons.math3.linear.Array2DRowRealMatrix;
import org.apache.commons.math3.linear.ArrayRealVector;
import org.apache.commons.math3.linear.RealMatrix;
import org.apache.commons.math3.linear.RealVector;

/** Matrice de covariance des variations, indexée par instrument. */
public class Covariance {

    private final List<Instrument> instruments;
    private final RealMatrix matrice;

    public Covariance(List<Instrument> instruments, RealMatrix matrice) {
        if (matrice.getRowDimension() != instruments.size() || !matrice.isSquare()) {
            throw new IllegalArgumentException("matrice carrée, une ligne par instrument");
        }
        this.instruments = List.copyOf(instruments);
        this.matrice = matrice.copy();
    }

    public List<Instrument> instruments() {
        return instruments;
    }

    public double variance(Instrument instrument) {
        int i = indice(instrument);
        return matrice.getEntry(i, i);
    }

    public double ecartType(Instrument instrument) {
        return Math.sqrt(variance(instrument));
    }

    public double correlation(Instrument a, Instrument b) {
        double produit = ecartType(a) * ecartType(b);
        return produit == 0 ? 0 : matrice.getEntry(indice(a), indice(b)) / produit;
    }

    public RealMatrix matriceCorrelation() {
        int n = instruments.size();
        RealMatrix resultat = new Array2DRowRealMatrix(n, n);
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                resultat.setEntry(i, j, correlation(instruments.get(i), instruments.get(j)));
            }
        }
        return resultat;
    }

    /** Sous-matrice (lignes x colonnes), par exemple le bloc Sigma_fr de la couverture. */
    public RealMatrix bloc(List<Instrument> lignes, List<Instrument> colonnes) {
        RealMatrix resultat = new Array2DRowRealMatrix(lignes.size(), colonnes.size());
        for (int i = 0; i < lignes.size(); i++) {
            for (int j = 0; j < colonnes.size(); j++) {
                resultat.setEntry(i, j, matrice.getEntry(indice(lignes.get(i)), indice(colonnes.get(j))));
            }
        }
        return resultat;
    }

    /** x' Sigma x ; un instrument absent des expositions compte pour zéro. */
    public double formeQuadratique(Expositions x) {
        RealVector vecteur = new ArrayRealVector(x.vecteur(instruments), false);
        return vecteur.dotProduct(matrice.operate(vecteur));
    }

    private int indice(Instrument instrument) {
        int i = instruments.indexOf(instrument);
        if (i < 0) {
            throw new IllegalArgumentException("instrument absent de la covariance : " + instrument);
        }
        return i;
    }
}
