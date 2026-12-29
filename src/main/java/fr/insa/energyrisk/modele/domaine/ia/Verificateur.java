package fr.insa.energyrisk.modele.domaine.ia;

/**
 * Compare le nombre de l'IA à la bonne réponse de la question. La bonne réponse ne dépend que de la question et
 * de la fiche, jamais de ce que l'IA déclare : une réponse à une autre question, ou d'un autre calcul, est fausse.
 * Le calcul étant exact, « juste » veut dire exact : 1 % de 5 millions de dollars, ce n'est pas juste.
 */
public class Verificateur {

    public static final double TOLERANCE_CENTIME = 0.01;
    public static final double TOLERANCE_FRACTION = 0.0001;
    public static final double TOLERANCE_APPROCHE = 0.01;
    /** Marge pour les erreurs d'arrondi du calcul en virgule flottante. */
    private static final double MARGE = 1e-9;

    public ResultatVerification verifier(QuestionFermee question, FichePositions fiche, double valeur) {
        double reference = question.reference(fiche);
        return new ResultatVerification(valeur, reference, statut(question.unite(), valeur, reference));
    }

    private static StatutVerification statut(QuestionFermee.Unite unite, double valeur, double reference) {
        double ecart = Math.abs(valeur - reference);
        return switch (unite) {
            case CONTRATS -> ecart <= MARGE ? StatutVerification.JUSTE
                    : ecart <= 1 + MARGE ? StatutVerification.APPROCHE : StatutVerification.FAUX;
            case DOLLARS -> statut(ecart, TOLERANCE_CENTIME + 1e-6, reference);
            case FRACTION -> statut(ecart, TOLERANCE_FRACTION + MARGE, reference);
            case CHOIX -> ecart <= MARGE ? StatutVerification.JUSTE : StatutVerification.FAUX;
        };
    }

    private static StatutVerification statut(double ecart, double toleranceJuste, double reference) {
        if (ecart <= toleranceJuste) {
            return StatutVerification.JUSTE;
        }
        return ecart <= TOLERANCE_APPROCHE * Math.abs(reference) ? StatutVerification.APPROCHE : StatutVerification.FAUX;
    }
}
