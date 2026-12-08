package fr.insa.energyrisk.modele.domaine.port;

import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import java.util.Set;

/** Modèle de langage (API OpenAI dans l'application, réponses simulées dans les tests) : sans aucun outil. */
public interface ModeleLangage {

    /** Codes d'erreur pour lesquels toute autre question échouerait aussi : clé absente ou refusée, crédit épuisé. */
    Set<String> ERREURS_BLOQUANTES = Set.of("CLE_IA_ABSENTE", "CLE_IA_REFUSEE", "CREDIT_IA");

    /** ExceptionMetier si le service est indisponible, la clé absente ou la réponse hors format. */
    ReponseIA envoyer(GabaritPrompt prompt, FichePositions fiche, String question, String nomModele);
}
