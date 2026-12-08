package fr.insa.energyrisk.modele.domaine.ia;

import java.time.LocalDateTime;

/**
 * Un échange avec l'IA, enregistré même en erreur : {@code reponse} et {@code verification} vides si
 * {@code erreur} ; {@code versionBanc} vide hors banc d'essai ; {@code id} vaut 0 avant enregistrement.
 */
public record EchangeIA(long id, LocalDateTime date, String modele, String versionPrompt, String versionBanc,
                        String questionId, String question, FichePositions fiche, ReponseIA reponse,
                        ResultatVerification verification, String erreur) {

    public boolean reussi() {
        return reponse != null && erreur == null;
    }

    public QuestionFermee questionFermee() {
        return QuestionFermee.depuisIdentifiant(questionId);
    }

    public int jetons() {
        return reponse == null ? 0 : reponse.jetons();
    }

    public long dureeMs() {
        return reponse == null ? 0 : reponse.dureeMs();
    }
}
