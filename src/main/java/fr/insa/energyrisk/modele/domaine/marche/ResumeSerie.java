package fr.insa.energyrisk.modele.domaine.marche;

import java.time.LocalDate;

/** Bilan d'une série après une mise à jour ; {@code dernier} est vide si la série n'a aucun prix. */
public record ResumeSerie(String code, String source, int ajoutees, int ecartees, LocalDate dernier) {
}
