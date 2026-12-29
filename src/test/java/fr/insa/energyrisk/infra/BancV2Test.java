package fr.insa.energyrisk.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CalculScores;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.QuestionBanc;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.ia.ScoreBanc;
import fr.insa.energyrisk.modele.domaine.ia.StatutVerification;
import fr.insa.energyrisk.modele.domaine.ia.Verificateur;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Le banc d'essai est-il bien fait ? Bonnes réponses recoupées avec un calcul indépendant, données envoyées suffisantes,
 * aucune réponse dans ce qui est envoyé, et surtout : des modèles de contrôle dont on connaît le score attendu.
 * Un banc qui donnerait 100 % à un modèle répondant toujours la même chose ne mesurerait rien.
 */
class BancV2Test {

    /** Calcul exact en fractions, fait en Python, hors de l'application : scripts de contrôle du projet. */
    static final Map<String, Double> ORACLE = Map.ofEntries(
            Map.entry("P1/EXPOSITION_PHYSIQUE", 3068500.0),
            Map.entry("P1/EXPOSITION_CONTRATS", -2209320.0),
            Map.entry("P1/EXPOSITION_NETTE", 859180.0),
            Map.entry("P1/EXPOSITION_BRUTE", 5277820.0),
            Map.entry("P1/PART_PLUS_GROSSE_POSITION", 0.5813953488372093),
            Map.entry("P1/PART_COMPENSEE", 0.72),
            Map.entry("P1/CHOC_UNIFORME", -85918.0),
            Map.entry("P1/CHOC_DIFFERENCIE", -368220.0),
            Map.entry("P1/CONTRATS_A_AJOUTER", -14.0),
            Map.entry("P2/EXPOSITION_PHYSIQUE", 2850000.0),
            Map.entry("P2/EXPOSITION_CONTRATS", -1600074.0),
            Map.entry("P2/EXPOSITION_NETTE", 1249926.0),
            Map.entry("P2/EXPOSITION_BRUTE", 4450074.0),
            Map.entry("P2/PART_PLUS_GROSSE_POSITION", 0.4849357561245049),
            Map.entry("P2/PART_COMPENSEE", 0.5614294736842105),
            Map.entry("P2/CHOC_UNIFORME", -124992.6),
            Map.entry("P2/CHOC_DIFFERENCIE", -454981.5),
            Map.entry("P2/CONTRATS_A_AJOUTER", -13.0),
            Map.entry("P3/EXPOSITION_PHYSIQUE", -2596400.0),
            Map.entry("P3/EXPOSITION_CONTRATS", 1743680.0),
            Map.entry("P3/EXPOSITION_NETTE", -852720.0),
            Map.entry("P3/EXPOSITION_BRUTE", 4553680.0),
            Map.entry("P3/PART_PLUS_GROSSE_POSITION", 0.4290156532738357),
            Map.entry("P3/PART_COMPENSEE", 0.671576028346942),
            Map.entry("P3/CHOC_UNIFORME", 85272.0),
            Map.entry("P3/CHOC_DIFFERENCIE", 343000.0),
            Map.entry("P3/CONTRATS_A_AJOUTER", 14.0),
            Map.entry("P4/EXPOSITION_PHYSIQUE", 1438910.75),
            Map.entry("P4/EXPOSITION_CONTRATS", -759930.0),
            Map.entry("P4/EXPOSITION_NETTE", 678980.75),
            Map.entry("P4/EXPOSITION_BRUTE", 3267061.55),
            Map.entry("P4/PART_PLUS_GROSSE_POSITION", 0.2318942078088489),
            Map.entry("P4/PART_COMPENSEE", 0.5281286556515058),
            Map.entry("P4/CHOC_UNIFORME", -67898.075),
            Map.entry("P4/CHOC_DIFFERENCIE", -241690.725),
            Map.entry("P4/CONTRATS_A_AJOUTER", -11.0),
            Map.entry("P5/EXPOSITION_PHYSIQUE", 1030277.6),
            Map.entry("P5/EXPOSITION_CONTRATS", -509326.0),
            Map.entry("P5/EXPOSITION_NETTE", 520951.6),
            Map.entry("P5/EXPOSITION_BRUTE", 6156767.6),
            Map.entry("P5/PART_PLUS_GROSSE_POSITION", 0.18191404528571128),
            Map.entry("P5/PART_COMPENSEE", 0.4943580254486752),
            Map.entry("P5/CHOC_UNIFORME", -52095.16),
            Map.entry("P5/CHOC_DIFFERENCIE", -181751.78),
            Map.entry("P5/CONTRATS_A_AJOUTER", -6.0)
    );

    static final BancEssai BANC = new DepotIASQLite(null).chargerBanc();
    static final Verificateur VERIFICATEUR = new Verificateur();

    static double reference(QuestionBanc q) {
        return q.question().reference(q.fiche());
    }

    /** Ce que donnerait un modèle qui répond {@code reponse} à chaque question du banc. */
    static ResultatBanc passer(Function<QuestionBanc, Double> reponse) {
        List<EchangeIA> echanges = new ArrayList<>();
        long id = 1;
        for (QuestionBanc q : BANC.questions()) {
            double valeur = reponse.apply(q);
            echanges.add(new EchangeIA(id++, LocalDateTime.of(2026, 11, 3, 12, 0), "m", "v3", BANC.version(), q.id(), q.enonce(), q.fiche(),
                    new ReponseIA("calcul", valeur, 100, 1, "{}"), VERIFICATEUR.verifier(q.question(), q.fiche(), valeur), null));
        }
        return new CalculScores().calculer(echanges, BANC, 0.6);
    }

    // ------------------------------------------------------------------ le jeu de questions

    @Test
    void chaqueQuestionSurChaquePortefeuille() {
        assertEquals("banc-v2", BANC.version());
        assertEquals(45, BANC.questions().size());
        assertEquals(45, BANC.questions().stream().map(QuestionBanc::id).distinct().count());
        assertEquals(List.of(2, 3, 5, 8, 12), BANC.questions().stream().map(QuestionBanc::portefeuille).distinct()
                .map(p -> BANC.questions().stream().filter(q -> q.portefeuille().equals(p)).findFirst().orElseThrow().fiche().lignes().size())
                .toList());
    }

    @Test
    void toutesLesQuestionsOntUnObjetSurTousLesPortefeuilles() {
        BANC.questions().forEach(q -> assertTrue(q.question().applicable(q.fiche()), q.id()));
    }

    @Test
    void bonnesReponsesRecoupeesAvecLeCalculIndependant() {
        assertEquals(45, ORACLE.size());
        for (QuestionBanc q : BANC.questions()) {
            assertEquals(ORACLE.get(q.id()), reference(q), 1e-6, q.id());
        }
    }

    @Test
    void aucuneBonneReponseNulle() {
        BANC.questions().forEach(q -> assertNotEquals(0, reference(q), q.id()));
    }

    /** Recalcul à partir du seul JSON envoyé : si une donnée manquait à l'IA, ce calcul échouerait lui aussi. */
    @Test
    @SuppressWarnings("unchecked")
    void lesDonneesEnvoyeesSuffisentACalculerChaqueReponse() {
        for (QuestionBanc q : BANC.questions()) {
            List<Map<String, Object>> lignes = (List<Map<String, Object>>) q.fiche().contenu().get("positions");
            double physique = 0;
            double contrats = 0;
            double brute = 0;
            double plusGrosse = 0;
            double valeurContrat = 0;
            double expositionContrat = 0;
            for (Map<String, Object> l : lignes) {
                double x = (double) l.get("quantite") * (double) l.get("taille") * (double) l.get("prix");
                brute += Math.abs(x);
                plusGrosse = Math.max(plusGrosse, Math.abs(x));
                if (l.get("type").equals("contrat")) {
                    contrats += x;
                    if (Math.abs(x) > expositionContrat) {
                        expositionContrat = Math.abs(x);
                        valeurContrat = (double) l.get("taille") * (double) l.get("prix");
                    }
                } else {
                    physique += x;
                }
            }
            double attendu = switch (q.question()) {
                case EXPOSITION_PHYSIQUE -> physique;
                case EXPOSITION_CONTRATS -> contrats;
                case EXPOSITION_NETTE -> physique + contrats;
                case EXPOSITION_BRUTE -> brute;
                case PART_PLUS_GROSSE_POSITION -> plusGrosse / brute;
                case PART_COMPENSEE -> -contrats / physique;
                case CHOC_UNIFORME -> -0.10 * (physique + contrats);
                case CHOC_DIFFERENCIE -> -0.30 * physique - 0.25 * contrats;
                case CONTRATS_A_AJOUTER -> Math.round(-(physique + contrats) / valeurContrat);
                default -> throw new IllegalStateException("le banc de calcul n'a pas de question de raisonnement : " + q.id());
            };
            assertEquals(attendu, reference(q), 1e-6, q.id());
        }
    }

    @Test
    void aucuneReponseDansCeQuiEstEnvoye() throws Exception {
        ObjectMapper json = new ObjectMapper();
        for (QuestionBanc q : BANC.questions()) {
            String envoye = json.writeValueAsString(q.fiche().contenu()) + q.enonce();
            assertFalse(envoye.contains("exposition\""), q.id());
            double r = Math.abs(reference(q));
            switch (q.question().unite()) {
                case DOLLARS -> {
                    assertFalse(envoye.contains(String.format(Locale.ROOT, "%.2f", r)), q.id());
                    assertFalse(envoye.contains(Double.toString(r)), q.id());
                }
                case FRACTION -> assertFalse(envoye.contains(String.format(Locale.ROOT, "%.4f", r)), q.id());
                case CONTRATS -> {
                    // un petit entier se retrouve forcément dans des prix ou des quantités : rien à contrôler
                }
            }
        }
    }

    @Test
    void uneBonneReponseNeValidePasUneAutreQuestion() {
        for (QuestionBanc a : BANC.questions()) {
            for (QuestionBanc b : BANC.questions()) {
                if (a.portefeuille().equals(b.portefeuille()) && a.question() != b.question()) {
                    assertEquals(StatutVerification.FAUX, VERIFICATEUR.verifier(b.question(), b.fiche(), reference(a)).statut(),
                            a.id() + " donné comme réponse à " + b.id());
                }
            }
        }
    }

    @Test
    void uneReponseDUnAutrePortefeuilleEstFausse() {
        for (QuestionBanc a : BANC.questions()) {
            for (QuestionBanc b : BANC.questions()) {
                if (a.question() == b.question() && !a.portefeuille().equals(b.portefeuille())
                        && a.question().unite() != QuestionFermee.Unite.CONTRATS) {
                    assertEquals(StatutVerification.FAUX, VERIFICATEUR.verifier(b.question(), b.fiche(), reference(a)).statut(),
                            a.id() + " donné comme réponse à " + b.id());
                }
            }
        }
    }

    // ------------------------------------------------------------------ modèles de contrôle, au score connu d'avance

    @Test
    void leModeleParfaitObtientToutJuste() {
        ScoreBanc t = passer(BancV2Test::reference).total();
        assertEquals(45, t.justes());
        assertEquals(1.0, t.taux());
    }

    @Test
    void leModeleArrondiAuCentimeObtientToutJuste() {
        ScoreBanc t = passer(q -> switch (q.question().unite()) {
            case DOLLARS -> Math.round(reference(q) * 100) / 100.0;
            case FRACTION -> Math.round(reference(q) * 10_000) / 10_000.0;
            case CONTRATS, CHOIX -> reference(q);
        }).total();
        assertEquals(45, t.justes());
    }

    @Test
    void leModeleQuiRepondToujoursZeroNObtientRien() {
        ScoreBanc t = passer(q -> 0.0).total();
        assertEquals(0, t.justes());
        assertEquals(0, t.approchees());
    }

    @Test
    void leModeleQuiSeTrompeDeSigneNObtientRien() {
        ScoreBanc t = passer(q -> -reference(q)).total();
        assertEquals(0, t.justes());
        assertEquals(45, t.fausses());
    }

    /** Le défaut du premier banc : il donnait 100 % à un modèle qui répondait le même calcul à toutes les questions. */
    @Test
    void leModeleQuiRepondToujoursLaMemeChoseNObtientQueCetteQuestion() {
        ResultatBanc r = passer(q -> q.fiche().nette());
        assertEquals(5, r.total().justes());
        assertEquals(40, r.total().fausses());
        assertEquals(1.0, r.scores().stream().filter(s -> s.libelle().equals(QuestionFermee.EXPOSITION_NETTE.libelle()))
                .findFirst().orElseThrow().taux());
    }

    @Test
    void leModeleQuiRepondALaQuestionSuivanteNObtientRien() {
        List<QuestionBanc> questions = BANC.questions();
        ScoreBanc t = passer(q -> reference(questions.get((questions.indexOf(q) + 1) % questions.size()))).total();
        assertEquals(0, t.justes());
    }

    @Test
    void uneErreurDUnDemiPourCentEstApprocheePasJuste() {
        ScoreBanc t = passer(q -> reference(q) * 1.005).total();
        assertEquals(0, t.justes());
        assertEquals(45, t.approchees());
    }

    @Test
    void uneErreurDeDixPourCentEstFausse() {
        ScoreBanc t = passer(q -> reference(q) * 1.10).total();
        assertEquals(0, t.justes());
        assertEquals(44, t.fausses());      // seul -6,6 contrats au lieu de -6 reste à un contrat près
        assertEquals(1, t.approchees());
    }

    @Test
    void sansAucuneReponseToutEstRate() {
        ScoreBanc t = new CalculScores().calculer(List.of(), BANC, 0.6).total();
        assertEquals(45, t.questions());
        assertEquals(45, t.sansReponse());
        assertEquals(0, t.taux());
    }

    @Test
    void uneQuestionEnErreurResteAuDenominateur() {
        QuestionBanc q = BANC.questions().get(0);
        List<EchangeIA> echanges = List.of(new EchangeIA(1, LocalDateTime.of(2026, 11, 3, 12, 0), "m", "v3", BANC.version(), q.id(),
                q.enonce(), q.fiche(), null, null, "Panne."));
        ResultatBanc r = new CalculScores().calculer(echanges, BANC, 0.6);
        assertEquals(45, r.total().questions());
        assertEquals(45, r.total().sansReponse());
    }

    @Test
    void scoresParNiveauQuestionEtPortefeuille() {
        List<ScoreBanc> scores = passer(BancV2Test::reference).scores();
        assertEquals(3 + 9 + 5, scores.size());
        assertEquals(List.of(15, 20, 10), scores.stream().filter(s -> s.groupe().equals(CalculScores.PAR_NIVEAU))
                .map(ScoreBanc::questions).toList());
        assertTrue(scores.stream().filter(s -> s.groupe().equals(CalculScores.PAR_QUESTION)).allMatch(s -> s.questions() == 5));
        assertTrue(scores.stream().filter(s -> s.groupe().equals(CalculScores.PAR_PORTEFEUILLE)).allMatch(s -> s.questions() == 9));
        assertEquals("P5 (12 positions)", scores.get(scores.size() - 1).libelle());
    }
}
