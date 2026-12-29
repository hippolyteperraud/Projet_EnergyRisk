package fr.insa.energyrisk.modele.domaine.ia;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Banc d'essai versionné : chaque question fermée sur chaque portefeuille. Les prix sont figés dans le banc :
 * les bonnes réponses ne changent pas avec les données du jour.
 */
public record BancEssai(String version, List<QuestionBanc> questions) {

    public BancEssai {
        questions = List.copyOf(questions);
    }

    /** Toutes les questions fermées de calcul sur tous les portefeuilles, dans l'ordre. */
    public static BancEssai complet(String version, Map<String, FichePositions> portefeuilles) {
        return complet(version, portefeuilles, QuestionFermee.Famille.CALCUL);
    }

    /** Toutes les questions d'une famille (calcul ou raisonnement) sur tous les portefeuilles, dans l'ordre. */
    public static BancEssai complet(String version, Map<String, FichePositions> portefeuilles, QuestionFermee.Famille famille) {
        List<QuestionBanc> questions = new ArrayList<>();
        portefeuilles.forEach((nom, fiche) -> {
            for (QuestionFermee question : QuestionFermee.valeurs(famille)) {
                questions.add(new QuestionBanc(nom, fiche, question));
            }
        });
        return new BancEssai(version, questions);
    }

    /**
     * Les mêmes questions, dans un ordre où chaque tranche de neuf contient chacune des questions fermées une fois,
     * sur des portefeuilles différents : un passage partiel (essai, budget atteint) reste un échantillon équilibré,
     * et non les seuls petits portefeuilles du début.
     */
    public List<QuestionBanc> ordreEquilibre() {
        List<String> portefeuilles = questions.stream().map(QuestionBanc::portefeuille).distinct().toList();
        int n = portefeuilles.size();
        return questions.stream().sorted(Comparator
                        .comparingInt((QuestionBanc q) -> Math.floorMod(portefeuilles.indexOf(q.portefeuille()) - q.question().ordinal(), n))
                        .thenComparingInt(q -> q.question().ordinal()))
                .toList();
    }
}
