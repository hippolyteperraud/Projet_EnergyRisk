package fr.insa.energyrisk.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.BaseDeTest;
import fr.insa.energyrisk.doubles.IA;
import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CalculScores;
import fr.insa.energyrisk.modele.domaine.ia.CatalogueModelesIA;
import fr.insa.energyrisk.modele.domaine.ia.ComparaisonModeles;
import fr.insa.energyrisk.modele.domaine.ia.ConsommationModele;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.ModeleIA;
import fr.insa.energyrisk.modele.domaine.ia.QuestionBanc;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.ia.ResultatComparaison;
import fr.insa.energyrisk.modele.domaine.ia.StatutVerification;
import fr.insa.energyrisk.modele.domaine.ia.Verificateur;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        assertEquals("v4", prompt.version());
        assertTrue(prompt.texteSysteme().contains("Exposition nette"));
        assertTrue(prompt.texteSysteme().contains("QUESTIONS À CHOIX"));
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

    // ------------------------------------------------------------------ comparaison des modèles

    EchangeIA detaille(String modele, QuestionBanc q, double valeur, int entree, int sortie) {
        return new EchangeIA(0, LocalDateTime.of(2026, 12, 1, 10, 0), modele, "v3", "banc-v2", q.id(), q.enonce(), q.fiche(),
                new ReponseIA("démarche", valeur, entree + sortie, 900, "{}", entree, sortie),
                new Verificateur().verifier(q.question(), q.fiche(), valeur), null);
    }

    @Test
    void detailDesJetonsEnregistrePuisRelu() {
        QuestionBanc q = depot.chargerBanc().questions().get(0);
        depot.enregistrer(detaille("gpt-6-luna", q, 1, 950, 1800));
        ReponseIA relue = depot.echanges("banc-v2", "gpt-6-luna").get(0).reponse();
        assertTrue(relue.detaillee());
        assertEquals(950, relue.jetonsEntree());
        assertEquals(1800, relue.jetonsSortie());
        assertEquals(2750, relue.jetons());
        assertNull(relue.temperature());                     // pas notée : inconnue

        depot.enregistrer(new EchangeIA(0, LocalDateTime.of(2026, 12, 7, 10, 0), "gpt-5-nano", "v4", "banc-v2", q.id(), q.enonce(),
                q.fiche(), new ReponseIA("démarche", 1, 2400, 900, "{}", 900, 1500, 1.0),
                new Verificateur().verifier(q.question(), q.fiche(), 1), null));
        assertEquals(1.0, depot.echanges("banc-v2", "gpt-5-nano").get(0).reponse().temperature());
    }

    @Test
    void modelesUtilisesEtConsommationParModele() {
        BaseDeTest.executer(base, "INSERT INTO echange_ia (date, mode, modele, version_prompt, version_banc, question_id, question, fiche, "
                + "reponse_brute, appels_outils, jetons, duree_ms) VALUES "
                + "('2026-11-03T10:00:00', 'IA avec outils', 'gpt-4o-mini', 'v2', 'banc-v1', 'Q01', 'Ancienne ?', '{\"parametres\": {}}', "
                + "'{\"finale\": {}}', '[]', 5000, 10)");
        BancEssai banc = depot.chargerBanc();
        depot.enregistrer(detaille("gpt-6-luna", banc.questions().get(0), 1, 1000, 2000));
        depot.enregistrer(detaille("gpt-6-luna", banc.questions().get(1), 1, 1000, 3000));
        depot.enregistrer(reussi("banc-v2", banc.questions().get(2).id(), banc.questions().get(2).question(),
                banc.questions().get(2).fiche(), 1, LocalDateTime.of(2026, 12, 1, 11, 0)));          // 321 jetons, sans détail

        assertEquals(List.of("gpt-4o-mini", "gpt-6-luna", "modele-test"), depot.modelesUtilises());
        assertEquals(List.of("gpt-6-luna", "modele-test"), depot.modelesBanc("banc-v2"));
        List<ConsommationModele> c = depot.consommationParModele();
        assertEquals(new ConsommationModele("gpt-4o-mini", 1, 5000, 0, 0, 5000), c.get(0));     // ancien échange : JSON sans détail
        assertEquals(new ConsommationModele("gpt-6-luna", 2, 7000, 2000, 5000, 0), c.get(1));
        assertEquals(new ConsommationModele("modele-test", 1, 321, 0, 0, 321), c.get(2));
        assertEquals((2000 * 0.10 + 5000 * 0.50) / 1e6, c.get(1).cout(depot.chargerModeles().trouver("gpt-6-luna").orElseThrow()), 1e-15);
    }

    @Test
    void catalogueDesModelesAJour() {
        CatalogueModelesIA catalogue = depot.chargerModeles();
        assertTrue(catalogue.tarifsDu().matches("\\d{2}/\\d{2}/\\d{4}"));
        assertTrue(catalogue.modeles().size() >= 5);
        assertEquals(catalogue.modeles().size(), catalogue.modeles().stream().map(ModeleIA::nom).distinct().count());
        ModeleIA defaut = catalogue.trouver("gpt-4o-mini").orElseThrow();       // le modèle par défaut des paramètres
        assertEquals(0.15, defaut.prixEntree());
        assertEquals(0.60, defaut.prixSortie());
        assertTrue(catalogue.modeles().stream().allMatch(m -> m.prixEntree() > 0 && m.prixSortie() >= m.prixEntree()));
        for (String retire : List.of("gpt-4.1-nano", "o4-mini")) {          // retirés par OpenAI le 23/10/2026
            assertTrue(catalogue.trouver(retire).isEmpty(), retire);
        }
    }

    @Test
    void exportDeLaComparaison() throws Exception {
        BancEssai banc = depot.chargerBanc();
        Map<ModeleIA, List<EchangeIA>> echanges = new LinkedHashMap<>();
        for (String nom : List.of("a", "b")) {
            List<EchangeIA> liste = new ArrayList<>();
            for (QuestionBanc q : banc.questions()) {
                double valeur = nom.equals("a") ? q.question().reference(q.fiche()) : -q.question().reference(q.fiche());
                liste.add(detaille(nom, q, valeur, 1000, 200));
            }
            echanges.put(new ModeleIA(nom, 1, 2, false, ""), liste);
        }
        ResultatComparaison r = new ComparaisonModeles(new CalculScores()).comparer(banc, "v3", echanges);

        List<Path> fichiers = depot.exporterComparaison(r, dossier.resolve("comparaison"));

        assertEquals(4, fichiers.size());
        List<String> modeles = Files.readAllLines(fichiers.get(0));
        assertEquals(1 + 2 + 1, modeles.size());
        assertTrue(modeles.get(1).startsWith("1;a;1.0000;2.0000;45;45;45;45;0;0;0;0;1.0000;1.0000;"), modeles.get(1));
        assertTrue(modeles.get(2).endsWith(";200.0000;0;45;0;0;0;0;0"), modeles.get(2));      // 45 signes inversés
        assertEquals(1 + 45, Files.readAllLines(fichiers.get(1)).size());
        assertTrue(Files.readAllLines(fichiers.get(2)).get(1).startsWith("a;b;45;45;0;0.0000;oui"));
        assertTrue(Files.readAllLines(fichiers.get(3)).contains("au_moins_un_juste;45"));
    }

    @Test
    void anciensEchangesAOutilsIgnoresMaisComptesDansLaConsommation() {
        BaseDeTest.executer(base, "INSERT INTO echange_ia (date, mode, modele, version_prompt, version_banc, question_id, question, fiche, "
                + "reponse_brute, appels_outils, jetons, duree_ms) VALUES "
                + "('2026-11-03T10:00:00', 'IA avec outils', 'modele-test', 'v2', 'banc-v1', 'Q01', 'Ancienne ?', '{\"parametres\": {}}', '{\"finale\": {}}', '[]', 5000, 10), "
                + "('2026-11-03T10:00:01', 'IA seule', 'modele-test', 'v2', NULL, NULL, 'Question libre ?', '{\"parametres\": {}}', '{\"finale\": {}}', NULL, 700, 10)");

        assertTrue(depot.echangesAnalyste("modele-test").isEmpty());
        assertTrue(depot.echanges("banc-v2", "modele-test").isEmpty());
        assertEquals(2, depot.consommation().echanges());
        assertEquals(5700, depot.consommation().jetons());
    }
}
