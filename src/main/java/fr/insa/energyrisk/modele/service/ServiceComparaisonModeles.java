package fr.insa.energyrisk.modele.service;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CatalogueModelesIA;
import fr.insa.energyrisk.modele.domaine.ia.ComparaisonModeles;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.EstimationCout;
import fr.insa.energyrisk.modele.domaine.ia.LancementComparaison;
import fr.insa.energyrisk.modele.domaine.ia.ModeleIA;
import fr.insa.energyrisk.modele.domaine.ia.QuestionBanc;
import fr.insa.energyrisk.modele.domaine.ia.ResultatComparaison;
import fr.insa.energyrisk.modele.domaine.port.DepotIA;
import fr.insa.energyrisk.modele.domaine.port.ModeleLangage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleConsumer;
import java.util.stream.Collectors;

/**
 * Comparaison des modèles d'IA sur le banc d'essai : le même banc, le même prompt, plusieurs modèles. Avant tout
 * appel, le coût de chacun est estimé ; un passage ne dépense jamais plus que son plafond en dollars, ne repose
 * jamais une question déjà répondue (le banc ne se passe qu'une fois par modèle) et, partiel, reste un échantillon
 * équilibré du banc. La comparaison elle-même se recalcule et s'exporte sans aucun appel.
 */
public class ServiceComparaisonModeles {

    /** Plafond de dépense proposé pour un passage, en dollars. */
    public static final double PLAFOND_PROPOSE = 0.50;

    private final DepotIA depotIA;
    private final ServiceAnalysteIA analyste;
    private final ComparaisonModeles comparaison;
    private final ServiceParametres parametres;

    public ServiceComparaisonModeles(DepotIA depotIA, ServiceAnalysteIA analyste, ComparaisonModeles comparaison,
                                     ServiceParametres parametres) {
        this.depotIA = depotIA;
        this.analyste = analyste;
        this.comparaison = comparaison;
        this.parametres = parametres;
    }

    public CatalogueModelesIA catalogue() {
        return depotIA.chargerModeles();
    }

    /** Le banc des écrans : celui de raisonnement. */
    public BancEssai banc() {
        return depotIA.chargerBancActif();
    }

    public String versionPrompt() {
        return analyste.versionPrompt();
    }

    /** Le catalogue, puis les modèles déjà passés au banc et celui des paramètres s'ils n'y sont pas. */
    public List<ModeleIA> modelesProposes() {
        CatalogueModelesIA catalogue = catalogue();
        Parametres p = parametres.lire();
        Map<String, ModeleIA> proposes = new LinkedHashMap<>();
        catalogue.modeles().forEach(m -> proposes.put(m.nom(), m));
        List<String> autres = new ArrayList<>(depotIA.modelesBanc(banc().version()));
        autres.add(p.modeleIA());
        autres.forEach(nom -> proposes.computeIfAbsent(nom, n -> catalogue.ou(n, p.tarifMillionJetons())));
        return List.copyOf(proposes.values());
    }

    /** Coût estimé de chaque modèle pour ses questions restantes, dans la limite de {@code questionsParModele} ; aucun appel. */
    public List<EstimationCout> estimer(List<String> modeles, int questionsParModele) {
        BancEssai banc = banc();
        String prompt = versionPrompt();
        CatalogueModelesIA catalogue = catalogue();
        double tarif = parametres.lire().tarifMillionJetons();
        return modeles.stream().map(nom -> estimer(banc, prompt, catalogue.ou(nom, tarif), questionsParModele)).toList();
    }

    private EstimationCout estimer(BancEssai banc, String prompt, ModeleIA modele, int questionsParModele) {
        int restants = aPoser(banc, prompt, modele.nom()).size();
        int aPoser = Math.min(restants, Math.max(0, questionsParModele));
        List<EchangeIA> mesures = depotIA.echanges(banc.version(), modele.nom()).stream()
                .filter(e -> e.reussi() && e.reponse().detaillee()).toList();
        if (mesures.isEmpty()) {
            return new EstimationCout(modele, restants, aPoser, ModeleIA.ENTREE_ESTIMEE, modele.sortieEstimee(), false);
        }
        return new EstimationCout(modele, restants, aPoser,
                mesures.stream().mapToInt(e -> e.reponse().jetonsEntree()).average().orElseThrow(),
                mesures.stream().mapToInt(e -> e.reponse().jetonsSortie()).average().orElseThrow(), true);
    }

    /**
     * Pose à chaque modèle, l'un après l'autre, au plus {@code questionsParModele} de ses questions sans réponse, dans
     * l'ordre équilibré du banc. S'arrête dès que la dépense du passage atteint {@code plafondDollars} ; pour un
     * modèle, quand le budget de jetons des paramètres est atteint. Un modèle inconnu ou qui refuse un réglage est
     * écarté dès sa première question et le passage continue avec le suivant ; une erreur qui toucherait tous les
     * modèles (clé, crédit, réseau) l'arrête sur cette exception métier, réponses déjà obtenues conservées.
     * Une question restée sans réponse exploitable (délai dépassé, réponse hors format) compte dans la dépense à son
     * prix estimé : l'API a pu la facturer sans que ses jetons nous parviennent.
     */
    public LancementComparaison lancer(List<String> modeles, int questionsParModele, double plafondDollars,
                                       DoubleConsumer progression) {
        List<String> choisis = modeles.stream().map(String::strip).filter(n -> !n.isEmpty()).distinct().toList();
        if (choisis.isEmpty()) {
            throw new ExceptionMetier("AUCUN_MODELE", "Cochez au moins un modèle à comparer.");
        }
        if (!(plafondDollars > 0) || !Double.isFinite(plafondDollars)) {
            throw new ExceptionMetier("PLAFOND_INVALIDE", "Le plafond de dépense doit être un montant positif, en dollars.");
        }
        if (questionsParModele < 1) {
            throw new ExceptionMetier("QUESTIONS_INVALIDES", "Posez au moins une question par modèle.");
        }
        BancEssai banc = banc();
        String prompt = versionPrompt();
        Parametres p = parametres.lire();
        CatalogueModelesIA catalogue = catalogue();
        Map<ModeleIA, List<QuestionBanc>> plan = new LinkedHashMap<>();
        Map<ModeleIA, Double> prixEstime = new LinkedHashMap<>();
        for (String nom : choisis) {
            List<QuestionBanc> questions = aPoser(banc, prompt, nom);
            ModeleIA modele = catalogue.ou(nom, p.tarifMillionJetons());
            plan.put(modele, questions.subList(0, Math.min(questions.size(), questionsParModele)));
            EstimationCout estimation = estimer(banc, prompt, modele, 1);
            prixEstime.put(modele, (estimation.entreeParQuestion() * modele.prixEntree()
                    + estimation.sortieParQuestion() * modele.prixSortie()) / 1_000_000);
        }
        int total = Math.max(1, plan.values().stream().mapToInt(List::size).sum());
        int faites = 0;
        int posees = 0;
        int sansReponse = 0;
        double depense = 0;
        boolean plafondAtteint = false;
        List<String> remarques = new ArrayList<>();
        parModele:
        for (Map.Entry<ModeleIA, List<QuestionBanc>> etape : plan.entrySet()) {
            ModeleIA modele = etape.getKey();
            long jetons = 0;
            for (QuestionBanc q : etape.getValue()) {
                if (depense >= plafondDollars) {
                    plafondAtteint = true;
                    break parModele;
                }
                if (jetons >= p.budgetJetons()) {
                    remarques.add(modele.nom() + " : budget de " + p.budgetJetons() + " jetons atteint, banc partiel.");
                    break;
                }
                try {
                    EchangeIA e = analyste.poserBanc(q, banc.version(), modele.nom());
                    jetons += e.jetons();
                    depense += e.reussi() ? modele.cout(e.reponse()) : prixEstime.get(modele);
                    sansReponse += e.reussi() ? 0 : 1;
                    posees++;
                } catch (ExceptionMetier erreur) {
                    if (!ModeleLangage.ERREURS_DU_MODELE.contains(erreur.getCode())) {
                        throw erreur;
                    }
                    remarques.add(modele.nom() + " écarté : " + erreur.getMessage());
                    break;
                }
                progression.accept(++faites / (double) total);
            }
        }
        if (sansReponse > 0) {
            remarques.add(sansReponse + " question(s) sans réponse exploitable (délai, format) : comptée(s) au prix estimé, "
                    + "car l'API a pu les facturer ; elles seront reposées au prochain passage.");
        }
        if (plafondAtteint) {
            remarques.add("Plafond de dépense atteint : le passage s'est arrêté ; relancez-le pour continuer.");
        }
        progression.accept(1.0);
        return new LancementComparaison(comparer(), posees, depense, plafondAtteint, remarques);
    }

    /** Comparaison de tous les modèles passés sur ce banc avec ce prompt, réponses revérifiées ; aucun appel. */
    public ResultatComparaison comparer() {
        BancEssai banc = banc();
        String prompt = versionPrompt();
        CatalogueModelesIA catalogue = catalogue();
        double tarif = parametres.lire().tarifMillionJetons();
        Map<ModeleIA, List<EchangeIA>> echanges = new LinkedHashMap<>();
        for (String nom : depotIA.modelesBanc(banc.version())) {
            echanges.put(catalogue.ou(nom, tarif), echanges(banc, prompt, nom).stream().map(analyste::reverifier).toList());
        }
        return comparaison.comparer(banc, prompt, echanges);
    }

    public List<Path> exporter(Path dossier) {
        return depotIA.exporterComparaison(comparer(), dossier);
    }

    /** Questions de ce banc encore sans réponse de ce modèle avec ce prompt, dans l'ordre équilibré. */
    private List<QuestionBanc> aPoser(BancEssai banc, String prompt, String nom) {
        Set<String> repondues = echanges(banc, prompt, nom).stream().filter(EchangeIA::reussi).map(EchangeIA::questionId)
                .collect(Collectors.toSet());
        return banc.ordreEquilibre().stream().filter(q -> !repondues.contains(q.id())).toList();
    }

    private List<EchangeIA> echanges(BancEssai banc, String prompt, String nom) {
        return depotIA.echanges(banc.version(), nom).stream().filter(e -> e.versionPrompt().equals(prompt)).toList();
    }
}
