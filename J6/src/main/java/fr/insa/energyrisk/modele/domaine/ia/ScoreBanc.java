package fr.insa.energyrisk.modele.domaine.ia;

/** Bilan d'un groupe de questions du banc : une question sans réponse compte comme une question ratée. */
public record ScoreBanc(String groupe, String libelle, int questions, int justes, int approchees, int fausses,
                        int sansReponse) {

    /** Part des questions du groupe répondues juste ; le dénominateur ne dépend pas de ce que l'IA a répondu. */
    public double taux() {
        return questions == 0 ? 0 : (double) justes / questions;
    }
}
