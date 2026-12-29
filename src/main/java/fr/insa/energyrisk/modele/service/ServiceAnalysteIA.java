package fr.insa.energyrisk.modele.service;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.ia.CatalogueModelesIA;
import fr.insa.energyrisk.modele.domaine.ia.ConsommationIA;
import fr.insa.energyrisk.modele.domaine.ia.ConsommationModele;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.ModeleIA;
import fr.insa.energyrisk.modele.domaine.ia.QuestionBanc;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.ia.Verificateur;
import fr.insa.energyrisk.modele.domaine.port.DepotIA;
import fr.insa.energyrisk.modele.domaine.port.DepotMarche;
import fr.insa.energyrisk.modele.domaine.port.DepotPortefeuille;
import fr.insa.energyrisk.modele.domaine.port.ModeleLangage;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;

/**
 * UC6 : pose à l'IA une question fermée sur les positions, compare son nombre à la bonne réponse et enregistre
 * l'échange, même en erreur. L'IA n'a aucun outil et ne reçoit que la fiche des positions.
 */
public class ServiceAnalysteIA {

    private final DepotMarche marche;
    private final DepotPortefeuille portefeuilles;
    private final DepotIA depotIA;
    private final ModeleLangage modele;
    private final Verificateur verificateur;
    private final ServiceParametres parametres;

    public ServiceAnalysteIA(DepotMarche marche, DepotPortefeuille portefeuilles, DepotIA depotIA, ModeleLangage modele,
                             Verificateur verificateur, ServiceParametres parametres) {
        this.marche = marche;
        this.portefeuilles = portefeuilles;
        this.depotIA = depotIA;
        this.modele = modele;
        this.verificateur = verificateur;
        this.parametres = parametres;
    }

    /**
     * Échanges et jetons cumulés, coût estimé (objectif : moins de 5 $ sur le projet) : chaque modèle à ses tarifs du
     * catalogue, entrée et sortie séparées quand l'API les a détaillées ; un modèle hors catalogue, au tarif actuel.
     */
    public ConsommationIA consommation() {
        ConsommationIA c = depotIA.consommation();
        CatalogueModelesIA catalogue = depotIA.chargerModeles();
        double tarif = parametres.lire().tarifMillionJetons();
        List<ConsommationModele> parModele = depotIA.consommationParModele();
        double cout = parModele.isEmpty() ? c.jetons() / 1_000_000.0 * tarif
                : parModele.stream().mapToDouble(m -> m.cout(catalogue.ou(m.modele(), tarif))).sum();
        return new ConsommationIA(c.echanges(), c.jetons(), cout);
    }

    // ------------------------------------------------------------------ choix du modèle

    /** Modèles proposés, avec leurs tarifs et la date du relevé. */
    public CatalogueModelesIA catalogue() {
        return depotIA.chargerModeles();
    }

    /** Le modèle qui répond aux questions : celui des paramètres, avec ses tarifs. */
    public ModeleIA modeleActif() {
        Parametres p = parametres.lire();
        return depotIA.chargerModeles().ou(p.modeleIA(), p.tarifMillionJetons());
    }

    /**
     * Fait répondre un autre modèle, enregistré dans les paramètres (le banc d'essai le suit). Pour un modèle du
     * catalogue, le tarif des paramètres devient son prix de sortie, le plus élevé : les estimations restent prudentes.
     */
    public ModeleIA changerModele(String nom) {
        String choisi = nom == null ? "" : nom.strip();
        Parametres p = parametres.lire();
        double tarif = depotIA.chargerModeles().trouver(choisi).map(ModeleIA::prixSortie).orElse(p.tarifMillionJetons());
        parametres.enregistrer(new Parametres(p.confiance(), p.horizonJours(), p.fenetreRisqueJours(), p.frequenceCouverture(),
                p.fenetreCouvertureSemaines(), choisi, tarif, p.budgetJetons()));
        return modeleActif();
    }

    /**
     * Réponses des autres modèles à chaque question, sur ces mêmes positions et ces mêmes prix : de quoi les comparer
     * sans rien redemander. Aucun appel.
     */
    public Map<QuestionFermee, Map<String, EchangeIA>> reponsesDesAutresModeles(FichePositions fiche) {
        String actif = parametres.lire().modeleIA();
        Map<QuestionFermee, Map<String, EchangeIA>> reponses = new LinkedHashMap<>();
        for (String nom : depotIA.modelesUtilises()) {
            if (nom.equals(actif)) {
                continue;
            }
            for (EchangeIA e : depotIA.echangesAnalyste(nom)) {
                if (e.reussi() && e.fiche().equals(fiche)) {
                    reponses.computeIfAbsent(e.questionFermee(), q -> new LinkedHashMap<>()).put(nom, e);
                }
            }
        }
        return reponses;
    }

    /** Ce que l'IA recevrait maintenant ; aucun appel. */
    public FichePositions fiche() {
        Portefeuille portefeuille = portefeuilles.charger();
        if (portefeuille.positions().isEmpty()) {
            throw new ExceptionMetier("PORTEFEUILLE_VIDE", "Aucune position : ajoutez d'abord une position dans l'écran principal.");
        }
        return FichePositions.depuis(portefeuille, marche.prixCourants());
    }

    /** Dernière réponse à chaque question, tant que positions et prix n'ont pas changé ; aucun appel. */
    public Map<QuestionFermee, EchangeIA> reponsesConservees(FichePositions fiche) {
        Map<QuestionFermee, EchangeIA> reponses = new LinkedHashMap<>();
        for (EchangeIA e : depotIA.echangesAnalyste(parametres.lire().modeleIA())) {
            if (e.fiche().equals(fiche)) {
                reponses.put(e.questionFermee(), e);
            }
        }
        return reponses;
    }

    /**
     * Une question sur le portefeuille actuel ; ne lève d'exception métier que pour une erreur bloquante (clé, crédit),
     * enregistrée elle aussi. Toute autre erreur est dans l'échange renvoyé.
     */
    public EchangeIA poser(QuestionFermee question) {
        FichePositions fiche = fiche();
        if (!question.applicable(fiche)) {
            throw new ExceptionMetier("QUESTION_SANS_OBJET", "Cette question n'a pas d'objet sur vos positions.");
        }
        return echanger(question, question.name(), fiche, null, parametres.lire().modeleIA());
    }

    /** Toutes les questions qui ont un objet sur le portefeuille actuel ; une erreur bloquante interrompt la série. */
    public List<EchangeIA> poserToutes(DoubleConsumer progression) {
        FichePositions fiche = fiche();
        List<QuestionFermee> questions = QuestionFermee.valeurs(QuestionFermee.Famille.CALCUL).stream()
                .filter(q -> q.applicable(fiche)).toList();
        String nomModele = parametres.lire().modeleIA();     // toute la série au même modèle
        List<EchangeIA> echanges = new ArrayList<>();
        for (QuestionFermee question : questions) {
            echanges.add(echanger(question, question.name(), fiche, null, nomModele));
            progression.accept(echanges.size() / (double) questions.size());
        }
        return echanges;
    }

    /** Question du banc d'essai, sur son portefeuille figé ; même règle d'erreur que {@link #poser}. */
    public EchangeIA poserBanc(QuestionBanc q, String versionBanc) {
        return poserBanc(q, versionBanc, parametres.lire().modeleIA());
    }

    /** Question du banc d'essai posée à un modèle désigné, sans toucher aux paramètres (comparaison des modèles). */
    public EchangeIA poserBanc(QuestionBanc q, String versionBanc, String nomModele) {
        return echanger(q.question(), q.id(), q.fiche(), versionBanc, nomModele);
    }

    /** Nouvelle vérification d'un échange enregistré, sans nouvel appel à l'IA. */
    public EchangeIA reverifier(EchangeIA e) {
        if (!e.reussi()) {
            return e;
        }
        return new EchangeIA(e.id(), e.date(), e.modele(), e.versionPrompt(), e.versionBanc(), e.questionId(), e.question(),
                e.fiche(), e.reponse(), verificateur.verifier(e.questionFermee(), e.fiche(), e.reponse().valeur()), null);
    }

    /** Version du prompt en vigueur : un score n'a de sens que pour un seul prompt. */
    public String versionPrompt() {
        return depotIA.chargerPrompt().version();
    }

    private EchangeIA echanger(QuestionFermee question, String questionId, FichePositions fiche, String versionBanc,
                               String nomModele) {
        GabaritPrompt prompt = depotIA.chargerPrompt();
        String enonce = question.enonce(fiche);
        LocalDateTime date = LocalDateTime.now();
        EchangeIA echange;
        ExceptionMetier bloquante = null;
        try {
            ReponseIA reponse = modele.envoyer(prompt, fiche, enonce, nomModele);
            echange = new EchangeIA(0, date, nomModele, prompt.version(), versionBanc, questionId, enonce, fiche, reponse,
                    verificateur.verifier(question, fiche, reponse.valeur()), null);
        } catch (ExceptionMetier | ExceptionTechnique e) {
            echange = new EchangeIA(0, date, nomModele, prompt.version(), versionBanc, questionId, enonce, fiche, null, null,
                    e.getMessage());
            if (e instanceof ExceptionMetier metier && ModeleLangage.ERREURS_BLOQUANTES.contains(metier.getCode())) {
                bloquante = metier;
            }
        }
        long id = depotIA.enregistrer(echange);
        if (bloquante != null) {
            throw bloquante;
        }
        return new EchangeIA(id, echange.date(), echange.modele(), echange.versionPrompt(), echange.versionBanc(),
                echange.questionId(), echange.question(), echange.fiche(), echange.reponse(), echange.verification(),
                echange.erreur());
    }
}
