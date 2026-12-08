package fr.insa.energyrisk.modele.domaine.commun;

import fr.insa.energyrisk.modele.domaine.risque.ParametresRisque;
import java.util.ArrayList;
import java.util.List;

/**
 * Paramètres réglables (UC8 ; document 3, « Paramètres »). Les bornes sont vérifiées par
 * {@link #valider()}.
 */
public record Parametres(double confiance, int horizonJours, int fenetreRisqueJours,
                         Frequence frequenceCouverture, int fenetreCouvertureSemaines,
                         String modeleIA, double tarifMillionJetons, int budgetJetons) {

    public static Parametres parDefaut() {
        return new Parametres(0.99, 1, 500, Frequence.HEBDOMADAIRE, 104,
                "gpt-4o-mini", 0.60, 500_000);
    }

    /** Messages d'erreur, un par paramètre hors bornes ; vide si tout est valide. */
    public List<String> valider() {
        List<String> erreurs = new ArrayList<>();
        if (confiance != 0.95 && confiance != 0.99) {
            erreurs.add("Le niveau de confiance doit être 95 % ou 99 %.");
        }
        verifier(erreurs, horizonJours, 1, 10, "L'horizon", "jours");
        verifier(erreurs, fenetreRisqueJours, 250, 2500, "La fenêtre de risque", "jours");
        if (frequenceCouverture == null) {
            erreurs.add("Choisissez la fréquence pour la couverture.");
        }
        verifier(erreurs, fenetreCouvertureSemaines, 52, 260, "La fenêtre de couverture", "semaines");
        if (modeleIA == null || modeleIA.isBlank()) {
            erreurs.add("Indiquez le nom du modèle d'IA.");
        }
        if (!(tarifMillionJetons >= 0) || !Double.isFinite(tarifMillionJetons)) {
            erreurs.add("Le tarif du modèle doit être un nombre positif ou nul.");
        }
        verifier(erreurs, budgetJetons, 1, 10_000_000, "Le budget du banc d'essai", "jetons");
        return erreurs;
    }

    /** Paramètres des méthodes de risque (UC3). */
    public ParametresRisque risque() {
        return new ParametresRisque(confiance, horizonJours, fenetreRisqueJours);
    }

    /** Fenêtre de couverture en nombre d'observations : semaines, ou 5 jours par semaine en quotidien. */
    public int fenetreCouvertureObservations() {
        return frequenceCouverture == Frequence.QUOTIDIENNE ? fenetreCouvertureSemaines * 5 : fenetreCouvertureSemaines;
    }

    private static void verifier(List<String> erreurs, long valeur, long min, long max, String nom, String unite) {
        if (valeur < min || valeur > max) {
            erreurs.add(nom + " : valeur permise de " + min + " à " + max + " " + unite + ".");
        }
    }
}
