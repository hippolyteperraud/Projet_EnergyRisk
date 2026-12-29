package fr.insa.energyrisk.modele.domaine.port;

import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import java.util.Set;

/** Modèle de langage (API OpenAI dans l'application, réponses simulées dans les tests) : sans aucun outil. */
public interface ModeleLangage {

    /**
     * Codes d'erreur pour lesquels toute autre question échouerait aussi : clé absente ou refusée, crédit épuisé,
     * service injoignable, modèle inconnu ou retiré, réglage refusé par le modèle. Une série s'arrête dès la première,
     * sans enchaîner des appels voués à l'échec.
     */
    Set<String> ERREURS_BLOQUANTES = Set.of("CLE_IA_ABSENTE", "CLE_IA_REFUSEE", "CREDIT_IA", "IA_INJOIGNABLE",
            "MODELE_IA_INCONNU", "PARAMETRE_IA_REFUSE");

    /** Erreurs bloquantes propres à un modèle : une comparaison passe alors au modèle suivant, au lieu de s'arrêter. */
    Set<String> ERREURS_DU_MODELE = Set.of("MODELE_IA_INCONNU", "PARAMETRE_IA_REFUSE");

    /**
     * ExceptionMetier si le service est indisponible, la clé absente ou la réponse hors format. {@code nomModele} peut
     * porter un effort de raisonnement : « gpt-5-nano@low » (voir {@code CatalogueModelesIA}).
     */
    ReponseIA envoyer(GabaritPrompt prompt, FichePositions fiche, String question, String nomModele);
}
