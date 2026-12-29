package fr.insa.energyrisk.modele.domaine.marche;

import java.util.Objects;

/** Produit physique ou contrat à terme ; identifié par son code (WTI, CL…). */
public abstract class Instrument {

    private final String code;
    private final String libelle;
    private final String unite;

    protected Instrument(String code, String libelle, String unite) {
        this.code = Objects.requireNonNull(code);
        this.libelle = libelle;
        this.unite = unite;
    }

    public String getCode() {
        return code;
    }

    public String getLibelle() {
        return libelle;
    }

    /** Unité de quantité (baril, gallon, MMBtu) ; les prix sont en dollars par unité. */
    public String getUnite() {
        return unite;
    }

    /** Quantité de l'unité par unité de position : 1 pour un produit, la taille pour un contrat. */
    public abstract double multiplicateur();

    @Override
    public boolean equals(Object autre) {
        return autre instanceof Instrument instrument && code.equals(instrument.code);
    }

    @Override
    public int hashCode() {
        return code.hashCode();
    }

    @Override
    public String toString() {
        return code;
    }
}
