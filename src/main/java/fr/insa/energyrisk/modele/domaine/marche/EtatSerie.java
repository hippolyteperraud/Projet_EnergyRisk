package fr.insa.energyrisk.modele.domaine.marche;

import java.time.LocalDate;

/** État d'une série en base : date du dernier prix (vide si aucun) et nombre de prix. */
public record EtatSerie(String code, String source, LocalDate dernierPrix, int nombrePrix) {
}
