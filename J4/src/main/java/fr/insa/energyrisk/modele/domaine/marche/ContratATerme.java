package fr.insa.energyrisk.modele.domaine.marche;

import java.util.Objects;

/** Contrat à terme NYMEX ; son prix est le dernier spot de son produit de valorisation (D9). */
public class ContratATerme extends Instrument {

    private final double taille;
    private final ProduitPhysique valorisation;

    public ContratATerme(String code, String libelle, String unite, double taille, ProduitPhysique valorisation) {
        super(code, libelle, unite);
        this.taille = taille;
        this.valorisation = Objects.requireNonNull(valorisation);
    }

    @Override
    public double multiplicateur() {
        return taille;
    }

    public ProduitPhysique getValorisation() {
        return valorisation;
    }
}
