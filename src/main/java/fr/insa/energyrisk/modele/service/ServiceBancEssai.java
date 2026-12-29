package fr.insa.energyrisk.modele.service;

import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CalculScores;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.QuestionBanc;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.port.DepotIA;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleConsumer;
import java.util.stream.Collectors;

/**
 * UC7 : pose une seule fois les questions du banc d'essai, dans la limite du budget de jetons, puis calcule les
 * scores ; scores recalculables et exportables sans nouvel appel. Les résultats valent pour une
 * version du banc, un modèle et une version du prompt : ils ne se mélangent jamais.
 */
public class ServiceBancEssai {

    /** Jetons estimés par question : prompt (~500), positions (jusqu'à ~700), démarche et réponse. */
    public static final int JETONS_ESTIMES_PAR_ECHANGE = 1_500;

    private final DepotIA depotIA;
    private final ServiceAnalysteIA analyste;
    private final CalculScores scores;
    private final ServiceParametres parametres;

    public ServiceBancEssai(DepotIA depotIA, ServiceAnalysteIA analyste, CalculScores scores, ServiceParametres parametres) {
        this.depotIA = depotIA;
        this.analyste = analyste;
        this.scores = scores;
        this.parametres = parametres;
    }

    /** Le banc des écrans : celui de raisonnement (le banc de calcul reste en base, avec ses échanges). */
    public BancEssai banc() {
        return depotIA.chargerBancActif();
    }

    /** Le modèle dont ce banc mesure la fiabilité : celui des paramètres. */
    public String modele() {
        return parametres.lire().modeleIA();
    }

    /** Version du prompt dont ce banc mesure la fiabilité. */
    public String versionPrompt() {
        return analyste.versionPrompt();
    }

    /** Questions encore sans réponse de ce modèle : le banc ne se passe qu'une fois, seules celles-là restent à poser. */
    public int restants() {
        return aPoser(banc()).size();
    }

    /** Coût estimé de ce qui reste à poser, en dollars ; 0 quand le banc est terminé. */
    public double estimerCout() {
        return restants() * (double) JETONS_ESTIMES_PAR_ECHANGE / 1_000_000 * parametres.lire().tarifMillionJetons();
    }

    /**
     * Pose chaque question restante, sans refaire celles déjà répondues ; s'arrête quand le budget de jetons est
     * atteint (résultats partiels conservés). Une erreur sur une question est enregistrée et le banc continue, sauf
     * une erreur bloquante (clé, crédit) : le banc s'arrête alors sur cette exception métier, échanges déjà faits conservés.
     */
    public ResultatBanc lancer(DoubleConsumer progression) {
        BancEssai banc = banc();
        Parametres p = parametres.lire();
        List<QuestionBanc> questions = aPoser(banc);
        int fait = 0;
        long jetons = 0;
        for (QuestionBanc q : questions) {
            if (jetons >= p.budgetJetons()) {
                break;
            }
            jetons += analyste.poserBanc(q, banc.version()).jetons();
            progression.accept(++fait / (double) questions.size());
        }
        progression.accept(1.0);
        return recalculer();
    }

    private List<QuestionBanc> aPoser(BancEssai banc) {
        Set<String> repondues = echanges(banc).stream().filter(EchangeIA::reussi).map(EchangeIA::questionId).collect(Collectors.toSet());
        return banc.questions().stream().filter(q -> !repondues.contains(q.id())).toList();
    }

    private List<EchangeIA> echanges(BancEssai banc) {
        String prompt = analyste.versionPrompt();
        return depotIA.echanges(banc.version(), parametres.lire().modeleIA()).stream()
                .filter(e -> e.versionPrompt().equals(prompt)).toList();
    }

    /** Scores à partir des échanges enregistrés de cette version du banc, du modèle et du prompt actuels, revérifiés. */
    public ResultatBanc recalculer() {
        BancEssai banc = banc();
        return scores.calculer(echanges(banc).stream().map(analyste::reverifier).toList(), banc,
                parametres.lire().tarifMillionJetons());
    }

    public List<Path> exporter(Path dossier) {
        return depotIA.exporter(recalculer(), dossier);
    }
}
