package fr.insa.energyrisk.modele.domaine.risque;

import fr.insa.energyrisk.modele.domaine.marche.Instrument;

/** Contribution d'Euler d'un instrument à la CVaR, en dollars et en part de la CVaR. */
public record Contribution(Instrument instrument, double valeur, double part) {
}
