package fr.insa.energyrisk.modele.domaine.port;

import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CatalogueModelesIA;
import fr.insa.energyrisk.modele.domaine.ia.ConsommationIA;
import fr.insa.energyrisk.modele.domaine.ia.ConsommationModele;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.ia.ResultatComparaison;
import java.nio.file.Path;
import java.util.List;

/** Prompt, banc d'essai et journal des échanges avec l'IA. */
public interface DepotIA {

    GabaritPrompt chargerPrompt();

    BancEssai chargerBanc();

    /** Le banc proposé dans les écrans ; par défaut, le seul banc du dépôt. */
    default BancEssai chargerBancActif() {
        return chargerBanc();
    }

    /** Enregistre l'échange et sa vérification ; renvoie l'identifiant attribué. */
    long enregistrer(EchangeIA echange);

    /** Échanges enregistrés d'une version du banc avec un modèle. */
    List<EchangeIA> echanges(String versionBanc, String modele);

    /** Questions fermées posées sur le portefeuille de l'utilisateur avec un modèle, de la plus ancienne à la plus récente. */
    List<EchangeIA> echangesAnalyste(String modele);

    /** Nombre d'échanges enregistrés et total des jetons consommés (coût laissé à 0). */
    ConsommationIA consommation();

    /** Écrit les tableaux du banc d'essai (CSV) dans le dossier ; renvoie les fichiers écrits. */
    List<Path> exporter(ResultatBanc resultat, Path dossier);

    // ------------------------------------------------------------------ comparaison des modèles

    /** Modèles proposés et leurs tarifs (ressource versionnée de l'application). */
    CatalogueModelesIA chargerModeles();

    /** Modèles qui ont au moins un échange enregistré sur cette version du banc, du premier utilisé au dernier. */
    List<String> modelesBanc(String versionBanc);

    /** Modèles qui ont au moins un échange enregistré, banc, analyste ou ancien banc, du premier utilisé au dernier. */
    List<String> modelesUtilises();

    /** Consommation cumulée de chaque modèle, pour un coût calculé à ses propres tarifs. */
    List<ConsommationModele> consommationParModele();

    /** Écrit les tableaux de la comparaison des modèles (CSV) dans le dossier ; renvoie les fichiers écrits. */
    List<Path> exporterComparaison(ResultatComparaison resultat, Path dossier);
}
