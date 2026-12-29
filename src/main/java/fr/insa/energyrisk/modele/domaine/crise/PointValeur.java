package fr.insa.energyrisk.modele.domaine.crise;

import java.time.LocalDate;

/** Variation cumulée de la valeur du portefeuille depuis le début de la crise, en dollars, à une date. */
public record PointValeur(LocalDate date, double valeur) {
}
