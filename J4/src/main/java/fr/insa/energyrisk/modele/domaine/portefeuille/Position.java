package fr.insa.energyrisk.modele.domaine.portefeuille;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.marche.ProduitPhysique;
import java.util.Objects;

/**
 * Position physique (produit détenable, quantité dans son unité) ou de couverture (contrat, nombre
 * entier de contrats). Quantité signée : positive pour un stock ou un achat, négative pour une
 * livraison promise ou une vente. Identifiant 0 : position pas encore enregistrée.
 */
public class Position {

    private final long id;
    private final Instrument instrument;
    private final double quantite;

    public Position(long id, Instrument instrument, double quantite) {
        Objects.requireNonNull(instrument);
        if (quantite == 0 || !Double.isFinite(quantite)) {
            throw new ExceptionMetier("QUANTITE_INVALIDE", "La quantité doit être un nombre non nul.");
        }
        if (instrument instanceof ProduitPhysique produit && !produit.estDetenable()) {
            throw new ExceptionMetier("QUANTITE_INVALIDE", produit.getLibelle() + " ne peut pas être détenu.");
        }
        if (instrument instanceof ContratATerme && quantite != Math.rint(quantite)) {
            throw new ExceptionMetier("QUANTITE_INVALIDE", "Un nombre de contrats doit être entier.");
        }
        this.id = id;
        this.instrument = instrument;
        this.quantite = quantite;
    }

    public long getId() {
        return id;
    }

    public Instrument getInstrument() {
        return instrument;
    }

    public double getQuantite() {
        return quantite;
    }

    public boolean estCouverture() {
        return instrument instanceof ContratATerme;
    }

    /** Exposition en dollars : quantité x multiplicateur x prix. */
    public double exposition(PrixCourants prix) {
        return quantite * instrument.multiplicateur() * prix.prix(instrument);
    }
}
