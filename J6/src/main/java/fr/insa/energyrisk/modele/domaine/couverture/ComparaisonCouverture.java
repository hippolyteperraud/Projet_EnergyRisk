package fr.insa.energyrisk.modele.domaine.couverture;

import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Les quatre stratégies et la couverture actuelle ({@code actuelle} vide si aucun contrat n'est détenu), comparées sur
 * la même fenêtre d'estimation (de {@code debut} à {@code fin}, {@code observations} variations à la fréquence
 * {@code frequence}) ; {@code expositionPhysique} et {@code expositionCouverture} sont celles du portefeuille actuel.
 */
public record ComparaisonCouverture(List<EvaluationStrategie> evaluations, EvaluationStrategie actuelle,
                                    double expositionPhysique, double expositionCouverture, Frequence frequence,
                                    LocalDate debut, LocalDate fin, int observations) {

    public ComparaisonCouverture {
        evaluations = List.copyOf(evaluations);
    }

    /** La référence : le risque du portefeuille sans aucun contrat. */
    public EvaluationStrategie sans() {
        return evaluations.get(0);
    }

    /**
     * La couverture de plus petite perte possible (VaR historique), c'est-à-dire le nombre que l'écran compare ;
     * à égalité, la couverture actuelle d'abord : rien à changer.
     */
    public EvaluationStrategie meilleure() {
        List<EvaluationStrategie> candidates = new ArrayList<>();
        if (actuelle != null) {
            candidates.add(actuelle);
        }
        candidates.addAll(evaluations);
        return candidates.stream().min(Comparator.comparingDouble(e -> e.historique().var())).orElseThrow();
    }

    /** La stratégie à plusieurs contrats, la dernière comparée : son risque de base est détaillé par produit. */
    public EvaluationStrategie varianceMinimale() {
        return evaluations.get(evaluations.size() - 1);
    }

    /** Les contrats à acheter ou à vendre pour passer de la couverture actuelle à la meilleure. */
    public List<Ajustement> ajustements() {
        Map<Instrument, Double> detenus = quantites(actuelle == null ? List.of() : actuelle.proposition().positions());
        Map<Instrument, Double> cibles = quantites(meilleure().proposition().positions());
        Set<Instrument> contrats = new LinkedHashSet<>(detenus.keySet());
        contrats.addAll(cibles.keySet());
        List<Ajustement> ajustements = new ArrayList<>();
        for (Instrument contrat : contrats) {
            long nombre = Math.round(cibles.getOrDefault(contrat, 0.0) - detenus.getOrDefault(contrat, 0.0));
            if (nombre != 0) {
                ajustements.add(new Ajustement((ContratATerme) contrat, nombre));
            }
        }
        return ajustements;
    }

    private static Map<Instrument, Double> quantites(List<Position> positions) {
        Map<Instrument, Double> quantites = new LinkedHashMap<>();
        positions.forEach(p -> quantites.merge(p.getInstrument(), p.getQuantite(), Double::sum));
        return quantites;
    }

    /** Un contrat à acheter ({@code nombre} positif) ou à vendre (négatif). */
    public record Ajustement(ContratATerme contrat, long nombre) {
    }
}
