package fr.insa.energyrisk.modele.domaine.risque;

/** Niveau de confiance (0,95 ou 0,99), horizon en jours et fenêtre en jours de variations quotidiennes. */
public record ParametresRisque(double confiance, int horizonJours, int fenetreJours) {

    public ParametresRisque {
        if (!(confiance > 0 && confiance < 1) || horizonJours < 1 || fenetreJours < 1) {
            throw new IllegalArgumentException("paramètres de risque invalides");
        }
    }
}
