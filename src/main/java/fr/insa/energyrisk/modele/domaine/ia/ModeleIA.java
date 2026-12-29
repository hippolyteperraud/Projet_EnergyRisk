package fr.insa.energyrisk.modele.domaine.ia;

/**
 * Un modèle de langage du catalogue (ressource {@code ia/modeles.json}) : son nom d'API, ses tarifs en dollars par
 * million de jetons (entrée, sortie) et s'il raisonne avant de répondre : ses jetons de raisonnement sont alors
 * facturés en sortie, et l'estimation d'un coût doit en tenir compte. {@code note} : retrait annoncé, remarque.
 */
public record ModeleIA(String nom, double prixEntree, double prixSortie, boolean raisonnement, String note) {

    /** Jetons envoyés par question, estimés tant qu'aucune réponse n'est mesurée : prompt (~650) et positions (2 à 12). */
    public static final int ENTREE_ESTIMEE = 1_200;
    /** Jetons reçus par question, estimés : démarche et nombre (modèle sans raisonnement). */
    public static final int SORTIE_ESTIMEE = 400;
    /** Jetons reçus par question, estimés prudemment pour un modèle qui raisonne. */
    public static final int SORTIE_ESTIMEE_RAISONNEMENT = 3_000;

    public ModeleIA {
        note = note == null ? "" : note;
    }

    /** Modèle absent du catalogue : le tarif des paramètres s'applique à tous ses jetons (règle d'avant le catalogue). */
    public static ModeleIA horsCatalogue(String nom, double tarifMillionJetons) {
        return new ModeleIA(nom, tarifMillionJetons, tarifMillionJetons, false, "hors catalogue : tarif des paramètres");
    }

    /** Coût estimé d'une question, tant qu'aucune réponse de ce modèle n'est mesurée. */
    public double coutEstimeParQuestion() {
        return cout(ENTREE_ESTIMEE, sortieEstimee());
    }

    /** Coût en dollars de jetons d'entrée et de sortie. */
    public double cout(long jetonsEntree, long jetonsSortie) {
        return (jetonsEntree * prixEntree + jetonsSortie * prixSortie) / 1_000_000;
    }

    /**
     * Coût d'une réponse : exact si l'API a détaillé ses jetons ; sinon tous ses jetons au prix de sortie, le plus
     * élevé, pour ne jamais sous-estimer.
     */
    public double cout(ReponseIA reponse) {
        if (reponse == null) {
            return 0;
        }
        return reponse.detaillee() ? cout(reponse.jetonsEntree(), reponse.jetonsSortie()) : cout(0, reponse.jetons());
    }

    /** Jetons de sortie attendus par question tant qu'aucune réponse de ce modèle n'est mesurée. */
    public int sortieEstimee() {
        return raisonnement ? SORTIE_ESTIMEE_RAISONNEMENT : SORTIE_ESTIMEE;
    }
}
