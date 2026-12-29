package fr.insa.energyrisk;

import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.port.ModeleLangage;

/**
 * Modèle de langage simulé pour les tests d'intégration : il retrouve la question d'après son énoncé et répond juste,
 * à partir de la seule fiche, sans aucun appel réseau.
 */
public class ModeleSimule implements ModeleLangage {

    public int envois;

    @Override
    public ReponseIA envoyer(GabaritPrompt prompt, FichePositions fiche, String question, String nomModele) {
        envois++;
        for (QuestionFermee q : QuestionFermee.values()) {
            if (q.applicable(fiche) && q.enonce(fiche).equals(question)) {
                return new ReponseIA("Réponse simulée.", q.reference(fiche), 800, 3, "{\"content\": \"réponse simulée\"}");
            }
        }
        throw new IllegalArgumentException("question inconnue : " + question);
    }
}
