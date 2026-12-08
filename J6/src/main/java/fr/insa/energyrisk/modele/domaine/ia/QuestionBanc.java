package fr.insa.energyrisk.modele.domaine.ia;

/** Une question du banc d'essai : une question fermée sur un portefeuille figé. */
public record QuestionBanc(String portefeuille, FichePositions fiche, QuestionFermee question) {

    /** Par exemple « P3/EXPOSITION_NETTE ». */
    public String id() {
        return portefeuille + "/" + question.name();
    }

    public String enonce() {
        return question.enonce(fiche);
    }
}
