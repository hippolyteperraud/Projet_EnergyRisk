package fr.insa.energyrisk.modele.domaine.ia;

/** Verdict sur le nombre répondu par l'IA, comparé à la bonne réponse (D16). */
public enum StatutVerification {
    /** Égal au centime (montant), à 0,01 point de pourcentage (part), au contrat exact (nombre de contrats). */
    JUSTE,
    /** Écart d'au plus 1 % (nombre de contrats : à un contrat près). */
    APPROCHE,
    FAUX
}
