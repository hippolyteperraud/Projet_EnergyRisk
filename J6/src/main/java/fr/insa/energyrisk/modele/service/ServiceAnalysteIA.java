package fr.insa.energyrisk.modele.service;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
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
 * l'échange, même en erreur (EF-A1 à A4). L'IA n'a aucun outil et ne reçoit que la fiche des positions.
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
        return echanger(question, question.name(), fiche, null);
    }

    /** Toutes les questions qui ont un objet sur le portefeuille actuel ; une erreur bloquante interrompt la série. */
    public List<EchangeIA> poserToutes(DoubleConsumer progression) {
        FichePositions fiche = fiche();
        List<QuestionFermee> questions = List.of(QuestionFermee.values()).stream().filter(q -> q.applicable(fiche)).toList();
        List<EchangeIA> echanges = new ArrayList<>();
        for (QuestionFermee question : questions) {
            echanges.add(echanger(question, question.name(), fiche, null));
            progression.accept(echanges.size() / (double) questions.size());
        }
        return echanges;
    }

    /** Question du banc d'essai, sur son portefeuille figé ; même règle d'erreur que {@link #poser}. */
    public EchangeIA poserBanc(QuestionBanc q, String versionBanc) {
        return echanger(q.question(), q.id(), q.fiche(), versionBanc);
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

    private EchangeIA echanger(QuestionFermee question, String questionId, FichePositions fiche, String versionBanc) {
        String nomModele = parametres.lire().modeleIA();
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
