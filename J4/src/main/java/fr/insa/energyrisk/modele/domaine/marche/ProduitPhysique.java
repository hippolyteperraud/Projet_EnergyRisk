package fr.insa.energyrisk.modele.domaine.marche;

/** Produit physique coté au comptant (série FRED) ; DIESEL_NY n'est pas détenable : il valorise HO. */
public class ProduitPhysique extends Instrument {

    private final String serieFred;
    private final boolean detenable;

    public ProduitPhysique(String code, String libelle, String unite, String serieFred, boolean detenable) {
        super(code, libelle, unite);
        this.serieFred = serieFred;
        this.detenable = detenable;
    }

    @Override
    public double multiplicateur() {
        return 1.0;
    }

    public boolean estDetenable() {
        return detenable;
    }

    public String getSerieFred() {
        return serieFred;
    }
}
