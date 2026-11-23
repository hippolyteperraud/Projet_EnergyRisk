package fr.insa.energyrisk.modele.domaine.risque;

import java.time.LocalDate;
import java.util.List;

/**
 * VaR et CVaR (pertes positives, en dollars) d'une méthode, avec les contributions à la CVaR.
 * {@code pertes} : pertes simulées de la méthode historique (vide en paramétrique).
 * {@code observations} : nombre de variations quotidiennes utilisées, de {@code debut} à {@code fin}.
 */
public record ResultatRisque(String methode, double var, double cvar, List<Contribution> contributions,
                             double[] pertes, LocalDate debut, LocalDate fin, int observations) {

    public ResultatRisque {
        contributions = List.copyOf(contributions);
        pertes = pertes.clone();
    }

    @Override
    public double[] pertes() {
        return pertes.clone();
    }
}
