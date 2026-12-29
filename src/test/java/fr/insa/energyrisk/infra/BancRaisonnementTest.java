package fr.insa.energyrisk.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CalculScores;
import fr.insa.energyrisk.modele.domaine.ia.DiagnosticErreur;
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
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Le banc de raisonnement est-il bien fait ? Bonnes réponses recoupées avec un calcul indépendant, réponses nettes
 * (elles ne dépendent pas de la précision d'un calcul), variées d'un portefeuille à l'autre, et des IA de contrôle au
 * score connu d'avance : répondre toujours le même numéro, ou confondre acheter et vendre, ne paie pas.
 */
class BancRaisonnementTest {

    /** Recalcul indépendant, en Python (script de contrôle du projet), des 45 bonnes réponses. */
    static final Map<String, Integer> ORACLE = Map.ofEntries(
            Map.entry("P1/HAUSSE_DES_PRIX", 1), Map.entry("P1/SENS_DE_LA_COUVERTURE", 2), Map.entry("P1/CONTRATS_DANS_UNE_CHUTE", 1),
            Map.entry("P1/POSITION_DOMINANTE", 1), Map.entry("P1/CONTRAT_ADAPTE", 1), Map.entry("P1/NIVEAU_DE_COUVERTURE", 1),
            Map.entry("P1/EFFET_D_UNE_VENTE", 2), Map.entry("P1/PIRE_SCENARIO", 3), Map.entry("P1/CONTRATS_POUR_LE_STOCK", -50),
            Map.entry("P2/HAUSSE_DES_PRIX", 1), Map.entry("P2/SENS_DE_LA_COUVERTURE", 2), Map.entry("P2/CONTRATS_DANS_UNE_CHUTE", 1),
            Map.entry("P2/POSITION_DOMINANTE", 3), Map.entry("P2/CONTRAT_ADAPTE", 2), Map.entry("P2/NIVEAU_DE_COUVERTURE", 2),
            Map.entry("P2/EFFET_D_UNE_VENTE", 2), Map.entry("P2/PIRE_SCENARIO", 3), Map.entry("P2/CONTRATS_POUR_LE_STOCK", -17),
            Map.entry("P3/HAUSSE_DES_PRIX", 2), Map.entry("P3/SENS_DE_LA_COUVERTURE", 1), Map.entry("P3/CONTRATS_DANS_UNE_CHUTE", 1),
            Map.entry("P3/POSITION_DOMINANTE", 4), Map.entry("P3/CONTRAT_ADAPTE", 3), Map.entry("P3/NIVEAU_DE_COUVERTURE", 3),
            Map.entry("P3/EFFET_D_UNE_VENTE", 1), Map.entry("P3/PIRE_SCENARIO", 3), Map.entry("P3/CONTRATS_POUR_LE_STOCK", -14),
            Map.entry("P4/HAUSSE_DES_PRIX", 2), Map.entry("P4/SENS_DE_LA_COUVERTURE", 1), Map.entry("P4/CONTRATS_DANS_UNE_CHUTE", 2),
            Map.entry("P4/POSITION_DOMINANTE", 1), Map.entry("P4/CONTRAT_ADAPTE", 4), Map.entry("P4/NIVEAU_DE_COUVERTURE", 1),
            Map.entry("P4/EFFET_D_UNE_VENTE", 1), Map.entry("P4/PIRE_SCENARIO", 2), Map.entry("P4/CONTRATS_POUR_LE_STOCK", 60),
            Map.entry("P5/HAUSSE_DES_PRIX", 1), Map.entry("P5/SENS_DE_LA_COUVERTURE", 2), Map.entry("P5/CONTRATS_DANS_UNE_CHUTE", 2),
            Map.entry("P5/POSITION_DOMINANTE", 9), Map.entry("P5/CONTRAT_ADAPTE", 1), Map.entry("P5/NIVEAU_DE_COUVERTURE", 3),
            Map.entry("P5/EFFET_D_UNE_VENTE", 2), Map.entry("P5/PIRE_SCENARIO", 1), Map.entry("P5/CONTRATS_POUR_LE_STOCK", 20));

    static final BancEssai BANC = new DepotIASQLite(null).chargerBancActif();
    static final Verificateur VERIFICATEUR = new Verificateur();

    static double reference(QuestionBanc q) {
        return q.question().reference(q.fiche());
    }

    /** Ce que donnerait une IA qui répond {@code reponse} à chaque question du banc. */
    static ResultatBanc passer(Function<QuestionBanc, Double> reponse) {
        List<EchangeIA> echanges = new ArrayList<>();
        long id = 1;
        for (QuestionBanc q : BANC.questions()) {
            double valeur = reponse.apply(q);
            echanges.add(new EchangeIA(id++, LocalDateTime.of(2026, 12, 7, 12, 0), "m", "v4", BANC.version(), q.id(), q.enonce(),
                    q.fiche(), new ReponseIA("raisonnement", valeur, 100, 1, "{}"), VERIFICATEUR.verifier(q.question(), q.fiche(), valeur),
                    null));
        }
        return new CalculScores().calculer(echanges, BANC, 0.6);
    }

    /** Répondre toujours ce numéro aux questions à choix (et 0 contrat à la dernière). */
    static ScoreBanc toujours(int numero) {
        return passer(q -> q.question().unite() == QuestionFermee.Unite.CHOIX ? numero : 0.0).total();
    }

    // ------------------------------------------------------------------ le jeu de questions

    @Test
    void neufQuestionsDeRaisonnementSurCinqPortefeuilles() {
        assertEquals("raisonnement-v1", BANC.version());
        assertEquals(45, BANC.questions().size());
        assertEquals(EnumSet.copyOf(QuestionFermee.valeurs(QuestionFermee.Famille.RAISONNEMENT)),
                BANC.questions().stream().map(QuestionBanc::question).collect(Collectors.toCollection(() -> EnumSet.noneOf(QuestionFermee.class))));
        assertEquals(List.of(2, 3, 5, 8, 12), BANC.questions().stream().map(QuestionBanc::portefeuille).distinct()
                .map(p -> BANC.questions().stream().filter(q -> q.portefeuille().equals(p)).findFirst().orElseThrow().fiche().lignes().size())
                .toList());
        assertEquals("banc-v2", new DepotIASQLite(null).chargerBanc().version());      // le banc de calcul reste chargeable
    }

    /** Chaque question a un objet, donc une réponse nette (voir les conditions d'applicabilité de chaque question). */
    @Test
    void toutesLesQuestionsOntUneReponseNette() {
        BANC.questions().forEach(q -> assertTrue(q.question().applicable(q.fiche()), q.id()));
    }

    @Test
    void bonnesReponsesRecoupeesAvecLeCalculIndependant() {
        assertEquals(45, ORACLE.size());
        for (QuestionBanc q : BANC.questions()) {
            assertEquals(ORACLE.get(q.id()), reference(q), 1e-9, q.id());
        }
    }

    @Test
    void chaqueChoixEstNumeroteDansLaQuestionEtChaqueReponseExpliquee() {
        for (QuestionBanc q : BANC.questions()) {
            String enonce = q.enonce();
            assertFalse(q.question().explication(q.fiche()).isBlank(), q.id());
            if (q.question().unite() == QuestionFermee.Unite.CHOIX) {
                List<String> choix = q.question().options(q.fiche());
                assertTrue(choix.size() >= 2, q.id());
                assertTrue(enonce.contains("Réponds par le numéro de ton choix : 1) " + choix.get(0)), enonce);
                assertTrue(q.question().libelleChoix(q.fiche(), reference(q)).startsWith((int) reference(q) + ") "), q.id());
            }
            assertFalse(enonce.contains("Pourquoi"), q.id());            // l'explication n'est jamais envoyée
        }
    }

    /** Une même question n'a pas toujours la même réponse : il faut raisonner sur chaque portefeuille. */
    @Test
    void lesBonnesReponsesVarientDUnPortefeuilleALAutre() {
        for (QuestionFermee type : QuestionFermee.valeurs(QuestionFermee.Famille.RAISONNEMENT)) {
            long differentes = BANC.questions().stream().filter(q -> q.question() == type).map(BancRaisonnementTest::reference).distinct().count();
            assertTrue(differentes >= 2, type.name());
        }
    }

    // ------------------------------------------------------------------ IA de contrôle, au score connu d'avance

    @Test
    void lIAParfaiteObtientToutJuste() {
        assertEquals(45, passer(BancRaisonnementTest::reference).total().justes());
    }

    @Test
    void repondreToujoursLeMemeNumeroNePaiePas() {
        assertEquals(17, toujours(1).justes());
        assertEquals(13, toujours(2).justes());
        assertEquals(7, toujours(3).justes());
    }

    /** L'erreur de raisonnement typique : se couvrir dans le mauvais sens. */
    @Test
    void confondreAcheterEtVendreEstUnMauvaisRaisonnement() {
        ResultatBanc r = passer(q -> q.question() == QuestionFermee.SENS_DE_LA_COUVERTURE ? 3 - reference(q) : reference(q));
        assertEquals(40, r.total().justes());
        assertEquals(5, r.total().fausses());
        r.details().stream().filter(d -> d.statut() == StatutVerification.FAUX)
                .forEach(d -> assertEquals(DiagnosticErreur.Type.MAUVAIS_CHOIX, d.diagnostic().type()));
    }

    @Test
    void unNumeroHorsDesChoixEstFauxEtDitIl() {
        QuestionBanc q = BANC.questions().stream().filter(x -> x.question() == QuestionFermee.HAUSSE_DES_PRIX).findFirst().orElseThrow();
        assertEquals(StatutVerification.FAUX, VERIFICATEUR.verifier(q.question(), q.fiche(), 7).statut());
        assertEquals("choix 7 (n'existe pas)", q.question().libelleChoix(q.fiche(), 7));
        assertEquals(StatutVerification.FAUX, VERIFICATEUR.verifier(q.question(), q.fiche(), 1.5).statut());
    }

    /** La seule question à nombre : à un contrat près, c'est arrondi ; le signe inversé est reconnu. */
    @Test
    void contratsPourLeStockJusteArrondiOuFaux() {
        QuestionBanc q = BANC.questions().stream().filter(x -> x.id().equals("P2/CONTRATS_POUR_LE_STOCK")).findFirst().orElseThrow();
        assertEquals(StatutVerification.JUSTE, VERIFICATEUR.verifier(q.question(), q.fiche(), -17).statut());
        assertEquals(StatutVerification.APPROCHE, VERIFICATEUR.verifier(q.question(), q.fiche(), -16).statut());   // « arrondi »
        assertEquals(StatutVerification.FAUX, VERIFICATEUR.verifier(q.question(), q.fiche(), 17).statut());
        assertEquals(DiagnosticErreur.Type.SIGNE_INVERSE,
                DiagnosticErreur.diagnostiquer(q.question(), q.fiche(), VERIFICATEUR.verifier(q.question(), q.fiche(), 17)).type());
        assertTrue(q.enonce().contains("Un contrat HO porte sur 42"), q.enonce());
    }

    @Test
    void unPassagePartielResteUnEchantillonEquilibre() {
        List<QuestionBanc> neuf = BANC.ordreEquilibre().subList(0, 9);
        assertEquals(EnumSet.copyOf(QuestionFermee.valeurs(QuestionFermee.Famille.RAISONNEMENT)),
                neuf.stream().map(QuestionBanc::question).collect(Collectors.toCollection(() -> EnumSet.noneOf(QuestionFermee.class))));
        assertEquals(5, neuf.stream().map(QuestionBanc::portefeuille).distinct().count());
    }

    @Test
    void scoresParQuestionDeRaisonnement() {
        List<ScoreBanc> parQuestion = passer(BancRaisonnementTest::reference).scores().stream()
                .filter(s -> s.groupe().equals(CalculScores.PAR_QUESTION)).toList();
        assertEquals(9, parQuestion.size());
        assertTrue(parQuestion.stream().allMatch(s -> s.questions() == 5 && s.justes() == 5));
        assertNull(QuestionFermee.EXPOSITION_NETTE.explication(BANC.questions().get(0).fiche()));   // calcul : pas d'explication
    }
}
