package fr.insa.energyrisk.modele.domaine.ia;

/**
 * Pourquoi une réponse de l'IA n'est pas juste : l'application connaît la bonne réponse de chaque question fermée sur
 * la fiche, elle peut donc reconnaître les fautes typiques, sans rien lire de la démarche et sans appel à l'IA.
 * {@code confondueAvec} : la question à laquelle l'IA a répondu à la place, pour {@link Type#AUTRE_QUESTION}.
 */
public record DiagnosticErreur(Type type, QuestionFermee confondueAvec) {

    /** Tolérance des rapprochements : celle d'une réponse approchée, 1 %. */
    private static final double TOLERANCE = Verificateur.TOLERANCE_APPROCHE;

    public enum Type {
        /** Approchée : à 1 % près (contrats : à un près), une erreur d'arrondi en cours de calcul. */
        ARRONDI("Presque juste (arrondi)"),
        /** La bonne valeur, au signe près : perte et gain, achat et vente confondus. */
        SIGNE_INVERSE("Signe inversé (+/−)"),
        /** Une part donnée en pourcentage (85,25) au lieu d'une fraction (0,8525). */
        POURCENTAGE("Pourcentage au lieu de fraction"),
        /** La bonne réponse d'une autre question fermée, sur les mêmes positions. */
        AUTRE_QUESTION("Répond à une autre question"),
        /** La bonne valeur à une puissance de dix près : virgule ou unité mal placée. */
        ORDRE_DE_GRANDEUR("Virgule mal placée (×10, ×100…)"),
        /** Aucune faute reconnue : erreur de calcul. */
        CALCUL("Erreur de calcul"),
        /** Question de raisonnement à choix : un autre choix que le bon. */
        MAUVAIS_CHOIX("Mauvais raisonnement");

        private final String libelle;

        Type(String libelle) {
            this.libelle = libelle;
        }

        public String libelle() {
            return libelle;
        }
    }

    /** Diagnostic d'une réponse vérifiée ; vide si elle est juste. */
    public static DiagnosticErreur diagnostiquer(QuestionFermee question, FichePositions fiche, ResultatVerification v) {
        if (v.statut() == StatutVerification.JUSTE) {
            return null;
        }
        if (v.statut() == StatutVerification.APPROCHE) {
            return new DiagnosticErreur(Type.ARRONDI, null);
        }
        if (question.unite() == QuestionFermee.Unite.CHOIX) {
            return new DiagnosticErreur(Type.MAUVAIS_CHOIX, null);
        }
        double valeur = v.valeurIA();
        double reference = v.reference();
        if (reference != 0 && proche(question, -valeur, reference)) {
            return new DiagnosticErreur(Type.SIGNE_INVERSE, null);
        }
        if (question.unite() == QuestionFermee.Unite.FRACTION && proche(question, valeur / 100, reference)) {
            return new DiagnosticErreur(Type.POURCENTAGE, null);
        }
        for (QuestionFermee autre : QuestionFermee.values()) {
            if (autre != question && autre.unite() == question.unite() && autre.famille() == question.famille()
                    && autre.applicable(fiche)
                    && proche(autre, valeur, autre.reference(fiche))) {
                return new DiagnosticErreur(Type.AUTRE_QUESTION, autre);
            }
        }
        if (reference != 0 && valeur != 0 && question.unite() != QuestionFermee.Unite.CONTRATS) {
            double puissance = Math.log10(Math.abs(valeur / reference));
            long entiere = Math.round(puissance);
            if (entiere != 0 && Math.signum(valeur) == Math.signum(reference)
                    && Math.abs(valeur / Math.pow(10, entiere) - reference) <= TOLERANCE * Math.abs(reference)) {
                return new DiagnosticErreur(Type.ORDRE_DE_GRANDEUR, null);
            }
        }
        return new DiagnosticErreur(Type.CALCUL, null);
    }

    /** « Répond à une autre question (Exposition physique) ». */
    public String libelle() {
        return confondueAvec == null ? type.libelle() : type.libelle() + " (" + confondueAvec.libelle() + ")";
    }

    /** Égal à 1 % près ; un nombre de contrats, à un près. */
    private static boolean proche(QuestionFermee question, double valeur, double reference) {
        double ecart = Math.abs(valeur - reference);
        if (question.unite() == QuestionFermee.Unite.CONTRATS) {
            return ecart <= 1 + 1e-9;
        }
        return ecart <= Math.max(TOLERANCE * Math.abs(reference), Verificateur.TOLERANCE_CENTIME);
    }
}
