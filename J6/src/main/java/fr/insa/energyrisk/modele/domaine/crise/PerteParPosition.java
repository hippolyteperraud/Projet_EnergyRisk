package fr.insa.energyrisk.modele.domaine.crise;

import fr.insa.energyrisk.modele.domaine.marche.Instrument;

/** Perte finale due à un instrument (négative : gain), en dollars. */
public record PerteParPosition(Instrument instrument, double perte) {
}
