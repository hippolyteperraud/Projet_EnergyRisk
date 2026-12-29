package fr.insa.energyrisk.modele.domaine.couverture;

import fr.insa.energyrisk.modele.domaine.risque.ResultatRisque;

/** Une couverture évaluée : sa proposition et la VaR et la CVaR historiques du portefeuille ainsi couvert. */
public record EvaluationStrategie(PropositionCouverture proposition, ResultatRisque historique) {
}
