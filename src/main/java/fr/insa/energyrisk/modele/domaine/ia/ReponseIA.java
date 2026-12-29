package fr.insa.energyrisk.modele.domaine.ia;

/**
 * Réponse de l'IA au format imposé : sa démarche (texte, non vérifié) et le nombre, seul vérifié ;
 * {@code brute} : le message du modèle tel que reçu, conservé pour la traçabilité.
 * {@code jetonsEntree} et {@code jetonsSortie} : détail des jetons facturés (prompt et réponse, raisonnement compris),
 * -1 s'il est inconnu (réponses enregistrées avant le catalogue des modèles).
 * {@code temperature} : celle de la requête, 1 quand le modèle impose la sienne (valeur par défaut de l'API) ; vide
 * si elle est inconnue (réponses plus anciennes).
 */
public record ReponseIA(String demarche, double valeur, int jetons, long dureeMs, String brute,
                        int jetonsEntree, int jetonsSortie, Double temperature) {

    /** Réponse sans détail des jetons. */
    public ReponseIA(String demarche, double valeur, int jetons, long dureeMs, String brute) {
        this(demarche, valeur, jetons, dureeMs, brute, -1, -1);
    }

    /** Réponse sans température connue. */
    public ReponseIA(String demarche, double valeur, int jetons, long dureeMs, String brute, int jetonsEntree, int jetonsSortie) {
        this(demarche, valeur, jetons, dureeMs, brute, jetonsEntree, jetonsSortie, null);
    }

    /** La même réponse, avec la température de sa requête. */
    public ReponseIA avecTemperature(double laTemperature) {
        return new ReponseIA(demarche, valeur, jetons, dureeMs, brute, jetonsEntree, jetonsSortie, laTemperature);
    }

    /** Vrai si l'API a détaillé les jetons d'entrée et de sortie : le coût est alors exact. */
    public boolean detaillee() {
        return jetonsEntree >= 0 && jetonsSortie >= 0;
    }
}
