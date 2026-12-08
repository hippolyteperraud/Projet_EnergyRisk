package fr.insa.energyrisk.modele.domaine.ia;

import java.util.List;

/** Résultats du banc d'essai : bilan général, par question, par niveau et par portefeuille ; détail de chaque question ; total des jetons, coût et durée. */
public record ResultatBanc(ScoreBanc total, List<ScoreBanc> scores, List<Detail> details, long jetons, double cout, long dureeMs) {

    public ResultatBanc {
        scores = List.copyOf(scores);
        details = List.copyOf(details);
    }

    /** Une question du banc : la réponse de l'IA ({@code echange} vide si elle n'a pas encore été posée) et la bonne réponse. */
    public record Detail(QuestionBanc question, double reference, EchangeIA echange) {

        public boolean repondue() {
            return echange != null && echange.reussi();
        }

        /** Vide sans réponse. */
        public StatutVerification statut() {
            return repondue() ? echange.verification().statut() : null;
        }
    }
}
