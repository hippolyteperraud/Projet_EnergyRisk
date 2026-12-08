package fr.insa.energyrisk.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.BaseDeTest;
import fr.insa.energyrisk.doubles.IA;
import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CalculScores;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.QuestionBanc;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.ia.StatutVerification;
import fr.insa.energyrisk.modele.domaine.ia.Verificateur;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Prompt, banc d'essai, enregistrement et relecture des échanges avec l'IA, export CSV. */
class DepotIASQLiteIT {

    @TempDir
    Path dossier;

    BaseSQLite base;
    DepotIASQLite depot;

    @BeforeEach
    void creerLaBase() {
        base = BaseDeTest.vide(dossier);
        depot = new DepotIASQLite(base);
    }

    EchangeIA reussi(String versionBanc, String questionId, QuestionFermee q, FichePositions fiche, double valeur, LocalDateTime date) {
        return new EchangeIA(0, date, "modele-test", "v3", versionBanc, questionId, q.enonce(fiche), fiche,
                new ReponseIA("démarche", valeur, 321, 1500, "{\"brut\": 1}"), new Verificateur().verifier(q, fiche, valeur), null);
    }

    @Test
    void promptVersionne() {
        GabaritPrompt prompt = depot.chargerPrompt();
        assertEquals("v3", prompt.version());
        assertTrue(prompt.texteSysteme().contains("Exposition nette"));
    }

    @Test
    void echangeEnregistrePuisRelu() {
        BancEssai banc = depot.chargerBanc();
        QuestionBanc q = banc.questions().get(2);
        double reference = q.question().reference(q.fiche());
        EchangeIA echange = reussi(banc.version(), q.id(), q.question(), q.fiche(), reference, LocalDateTime.of(2026, 11, 20, 10, 0));
        EchangeIA enErreur = new EchangeIA(0, LocalDateTime.of(2026, 11, 20, 10, 1), "modele-test", "v3", banc.version(),
                banc.questions().get(3).id(), "?", banc.questions().get(3).fiche(), null, null, "Service d'IA indisponible.");

        long id = depot.enregistrer(echange);
        depot.enregistrer(enErreur);
        List<EchangeIA> relus = depot.echanges(banc.version(), "modele-test");

        assertTrue(id > 0);
        assertEquals(2, relus.size());
        EchangeIA relu = relus.get(0);
        assertEquals(q.fiche(), relu.fiche());
        assertEquals(q.question(), relu.questionFermee());
        assertEquals(StatutVerification.JUSTE, relu.verification().statut());
        assertEquals(reference, relu.verification().reference());
        assertEquals(reference, relu.reponse().valeur());
        assertEquals("démarche", relu.reponse().demarche());
        assertEquals(321, relu.jetons());
        assertEquals("{\"brut\": 1}", relu.reponse().brute());
        assertNull(relus.get(1).reponse());
        assertNull(relus.get(1).verification());
        assertEquals("Service d'IA indisponible.", relus.get(1).erreur());

        ResultatBanc scores = new CalculScores().calculer(relus, banc, 0.6);
        assertEquals(1, scores.total().justes());
        List<Path> fichiers = depot.exporter(scores, dossier.resolve("banc"));
        assertEquals(2, fichiers.size());
        assertTrue(fichiers.stream().allMatch(Files::exists));
    }

    @Test
    void exportLisibleDansUnTableur() throws Exception {
        BancEssai banc = depot.chargerBanc();
        QuestionBanc q = banc.questions().get(0);
        depot.enregistrer(reussi(banc.version(), q.id(), q.question(), q.fiche(), 1, LocalDateTime.of(2026, 11, 20, 10, 0)));
        List<Path> fichiers = depot.exporter(new CalculScores().calculer(depot.echanges(banc.version(), "modele-test"), banc, 0.6),
                dossier.resolve("banc"));

        List<String> details = Files.readAllLines(fichiers.get(1));
        assertEquals(1 + 45, details.size());
        assertTrue(details.get(1).startsWith("P1;EXPOSITION_PHYSIQUE;1.0000;3068500.0000;") && details.get(1).contains("FAUX"), details.get(1));
        assertTrue(details.get(2).endsWith("SANS_REPONSE;"), details.get(2));
    }

    @Test
    void reponsesDeLAnalysteSepareesDuBanc() {
        FichePositions fiche = IA.fiche();
        QuestionFermee q = QuestionFermee.EXPOSITION_NETTE;
        depot.enregistrer(reussi(null, q.name(), q, fiche, 3_300_000, LocalDateTime.of(2026, 11, 20, 10, 0)));
        depot.enregistrer(reussi("banc-v2", "P1/" + q.name(), q, fiche, 3_300_000, LocalDateTime.of(2026, 11, 20, 10, 1)));

        List<EchangeIA> analyste = depot.echangesAnalyste("modele-test");
        assertEquals(1, analyste.size());
        assertEquals(q.name(), analyste.get(0).questionId());
        assertEquals(fiche, analyste.get(0).fiche());
        assertTrue(depot.echangesAnalyste("autre-modele").isEmpty());
        assertEquals(1, depot.echanges("banc-v2", "modele-test").size());
    }

    @Test
    void anciensEchangesAOutilsIgnores() {
        BaseDeTest.executer(base, "INSERT INTO echange_ia (date, mode, modele, version_prompt, version_banc, question_id, question, fiche, "
                + "reponse_brute, appels_outils, jetons, duree_ms) VALUES "
                + "('2026-11-03T10:00:00', 'IA avec outils', 'modele-test', 'v2', 'banc-v1', 'Q01', 'Ancienne ?', '{\"parametres\": {}}', '{\"finale\": {}}', '[]', 5000, 10), "
                + "('2026-11-03T10:00:01', 'IA seule', 'modele-test', 'v2', NULL, NULL, 'Question libre ?', '{\"parametres\": {}}', '{\"finale\": {}}', NULL, 700, 10)");

        assertTrue(depot.echangesAnalyste("modele-test").isEmpty());
        assertTrue(depot.echanges("banc-v2", "modele-test").isEmpty());
    }
}
