package fr.insa.energyrisk.modele.domaine.crise;

import java.time.LocalDate;
import java.util.List;
import java.util.OptionalDouble;

/**
 * Résultat d'une crise, sans et avec la couverture actuelle : pertes positives en dollars.
 * Perte maximale : la plus forte perte cumulée sur le parcours (0 si le portefeuille n'a jamais perdu).
 * Efficacité : 1 - variance des variations quotidiennes couvertes / non couvertes (vide sans couverture).
 */
public record ResultatCrise(String nom, double perteFinaleSans, double perteFinaleAvec, double perteMaxSans,
                            double perteMaxAvec, OptionalDouble efficacite, int observations,
                            LocalDate debut, LocalDate fin, List<PointValeur> trajectoireSans,
                            List<PointValeur> trajectoireAvec, List<PerteParPosition> pertesParPosition) {

    public ResultatCrise {
        trajectoireSans = List.copyOf(trajectoireSans);
        trajectoireAvec = List.copyOf(trajectoireAvec);
        pertesParPosition = List.copyOf(pertesParPosition);
    }
}
