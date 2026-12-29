package fr.insa.energyrisk;

import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.port.ModeleLangage;

/**
 * Plusieurs IA simulées, chacune avec ses fautes, pour voir les écrans du banc et de la comparaison sans aucun appel
 * réseau. Calcul : « gpt-4o-mini » se trompe sur le choc différencié et arrondit le nombre de contrats des gros
 * portefeuilles. Raisonnement : « gpt-4o-mini » confond acheter et vendre quand l'exposition est négative et arrondit
 * le nombre de contrats du stock ; « gpt-6-luna » juge mal le niveau de couverture des gros portefeuilles ;
 * « gpt-5.4-nano » se trompe de pire scénario quand la hausse des prix est le danger. Les autres ont tout juste.
 * Les IA qui raisonnent écrivent plus de jetons, et imposent leur température (1).
 */
public class ModelesSimulesVaries implements ModeleLangage {

    @Override
    public ReponseIA envoyer(GabaritPrompt prompt, FichePositions fiche, String question, String nomModele) {
        for (QuestionFermee q : QuestionFermee.values()) {
            if (q.applicable(fiche) && q.enonce(fiche).equals(question)) {
                double juste = q.reference(fiche);
                double valeur = switch (nomModele) {
                    case "gpt-4o-mini" -> switch (q) {
                        case CHOC_DIFFERENCIE -> juste * 1.07;
                        case CONTRATS_A_AJOUTER -> fiche.lignes().size() >= 8 ? juste + 1 : juste;
                        case SENS_DE_LA_COUVERTURE -> fiche.nette() < 0 ? 3 - juste : juste;
                        case CONTRATS_POUR_LE_STOCK -> juste + 1;
                        default -> juste;
                    };
                    case "gpt-6-luna" -> switch (q) {
                        case PART_PLUS_GROSSE_POSITION -> fiche.lignes().size() >= 5 ? juste * 100 : juste;
                        case NIVEAU_DE_COUVERTURE -> fiche.lignes().size() >= 5 ? 2 : juste;
                        default -> juste;
                    };
                    case "gpt-5.4-nano" -> switch (q) {
                        case CHOC_UNIFORME -> -juste;
                        case PIRE_SCENARIO -> juste == 2 ? 1 : juste;
                        default -> juste;
                    };
                    default -> juste;
                };
                boolean raisonne = !nomModele.startsWith("gpt-4");
                int sortie = raisonne ? 1600 : 180;
                return new ReponseIA(demarche(q, fiche, valeur, juste, nomModele), valeur, 950 + sortie, nomModele.length() * 300L,
                        "{\"content\": \"réponse simulée\"}", 950, sortie, raisonne ? 1.0 : 0.0);
            }
        }
        throw new IllegalArgumentException("question inconnue : " + question);
    }

    private static String demarche(QuestionFermee q, FichePositions fiche, double valeur, double juste, String nomModele) {
        if (valeur == juste) {
            String pourquoi = q.explication(fiche);
            return "Réponse simulée de " + nomModele + ". " + (pourquoi == null ? "Calcul fait position par position." : pourquoi);
        }
        return "Réponse simulée de " + nomModele + ", volontairement fausse pour montrer l'écran.";
    }
}
