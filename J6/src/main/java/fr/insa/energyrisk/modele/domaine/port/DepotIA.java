package fr.insa.energyrisk.modele.domaine.port;

import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import java.nio.file.Path;
import java.util.List;

/** Prompt, banc d'essai et journal des échanges avec l'IA. */
public interface DepotIA {

    GabaritPrompt chargerPrompt();

    BancEssai chargerBanc();

    /** Enregistre l'échange et sa vérification ; renvoie l'identifiant attribué. */
    long enregistrer(EchangeIA echange);

    /** Échanges enregistrés d'une version du banc avec un modèle. */
    List<EchangeIA> echanges(String versionBanc, String modele);

    /** Questions fermées posées sur le portefeuille de l'utilisateur avec un modèle, de la plus ancienne à la plus récente. */
    List<EchangeIA> echangesAnalyste(String modele);

    /** Écrit les tableaux du banc d'essai (CSV) dans le dossier ; renvoie les fichiers écrits. */
    List<Path> exporter(ResultatBanc resultat, Path dossier);
}
