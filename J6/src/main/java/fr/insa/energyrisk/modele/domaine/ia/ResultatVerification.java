package fr.insa.energyrisk.modele.domaine.ia;

/** Le nombre de l'IA, la bonne réponse et le verdict. */
public record ResultatVerification(double valeurIA, double reference, StatutVerification statut) {

    /** Valeur de l'IA moins la bonne réponse. */
    public double ecart() {
        return valeurIA - reference;
    }

    /** |écart| / |bonne réponse| ; pour une bonne réponse nulle, |écart|. */
    public double ecartRelatif() {
        return reference == 0 ? Math.abs(ecart()) : Math.abs(ecart() / reference);
    }
}
