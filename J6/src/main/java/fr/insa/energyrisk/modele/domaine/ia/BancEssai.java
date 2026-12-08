package fr.insa.energyrisk.modele.domaine.ia;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Banc d'essai versionné (D17) : chaque question fermée sur chaque portefeuille. Les prix sont figés dans le banc :
 * les bonnes réponses ne changent pas avec les données du jour.
 */
public record BancEssai(String version, List<QuestionBanc> questions) {

    public BancEssai {
        questions = List.copyOf(questions);
    }

    /** Toutes les questions fermées sur tous les portefeuilles, dans l'ordre. */
    public static BancEssai complet(String version, Map<String, FichePositions> portefeuilles) {
        List<QuestionBanc> questions = new ArrayList<>();
        portefeuilles.forEach((nom, fiche) -> {
            for (QuestionFermee question : QuestionFermee.values()) {
                questions.add(new QuestionBanc(nom, fiche, question));
            }
        });
        return new BancEssai(version, questions);
    }
}
