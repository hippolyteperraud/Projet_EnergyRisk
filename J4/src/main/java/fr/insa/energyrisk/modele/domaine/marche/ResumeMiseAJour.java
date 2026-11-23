package fr.insa.energyrisk.modele.domaine.marche;

import java.util.List;

/** Résumé d'une mise à jour des données ; {@code erreur} est vide quand {@code ok} est vrai. */
public record ResumeMiseAJour(boolean ok, List<ResumeSerie> series, double dureeSecondes, String erreur) {

    public ResumeMiseAJour {
        series = List.copyOf(series);
    }
}
