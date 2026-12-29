package fr.insa.energyrisk.modele.domaine.ia;

/**
 * Ce que coûterait un passage du banc pour un modèle, avant tout appel : questions encore sans réponse (dans la limite
 * demandée), jetons attendus par question et coût en dollars. {@code mesuree} : jetons moyens de ses réponses déjà
 * enregistrées ; sinon, estimation prudente du catalogue (un modèle qui raisonne écrit bien plus qu'il ne lit).
 */
public record EstimationCout(ModeleIA modele, int restants, int aPoser, double entreeParQuestion, double sortieParQuestion,
                             boolean mesuree) {

    public double cout() {
        return aPoser * (entreeParQuestion * modele.prixEntree() + sortieParQuestion * modele.prixSortie()) / 1_000_000;
    }
}
