package fr.insa.energyrisk.modele.domaine.ia;

/**
 * Réponse de l'IA au format imposé : sa démarche (texte, non vérifié) et le nombre, seul vérifié ;
 * {@code brute} : le message du modèle tel que reçu, conservé pour la traçabilité.
 */
public record ReponseIA(String demarche, double valeur, int jetons, long dureeMs, String brute) {
}
