package fr.insa.energyrisk.modele.domaine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.doubles.IA;
import fr.insa.energyrisk.infra.DepotIASQLite;
import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CalculScores;
import fr.insa.energyrisk.modele.domaine.ia.CatalogueModelesIA;
import fr.insa.energyrisk.modele.domaine.ia.ComparaisonModeles;
import fr.insa.energyrisk.modele.domaine.ia.DiagnosticErreur;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.ModeleIA;
import fr.insa.energyrisk.modele.domaine.ia.QuestionBanc;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.ia.ResultatComparaison;
import fr.insa.energyrisk.modele.domaine.ia.StatistiquesIA;
import fr.insa.energyrisk.modele.domaine.ia.Verificateur;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Comparaison des modèles : statistiques, diagnostic des erreurs, classement et lecture croisée, avec des modèles de
 * contrôle au résultat connu d'avance sur le vrai banc (45 questions). Aucun appel à l'IA.
 */
class ComparaisonModelesTest {

    static final BancEssai BANC = new DepotIASQLite(null).chargerBanc();
    static final Verificateur VERIFICATEUR = new Verificateur();
    static final ComparaisonModeles COMPARAISON = new ComparaisonModeles(new CalculScores());
    /** 1 $ le million de jetons d'entrée, 2 $ en sortie : 1 000 + 200 jetons coûtent 0,0014 $. */
    static final ModeleIA TARIF = new ModeleIA("m", 1.0, 2.0, false, "");

    static double reference(QuestionBanc q) {
        return q.question().reference(q.fiche());
    }

    static ModeleIA modele(String nom) {
        return new ModeleIA(nom, TARIF.prixEntree(), TARIF.prixSortie(), false, "");
    }

    /** Échanges d'un modèle qui répond {@code reponse} aux questions choisies ; 1 000 jetons lus, 200 écrits par réponse. */
    static List<EchangeIA> passer(String nom, List<QuestionBanc> questions, Function<QuestionBanc, Double> reponse) {
        List<EchangeIA> echanges = new ArrayList<>();
        long id = 1;
        for (QuestionBanc q : questions) {
            double valeur = reponse.apply(q);
            echanges.add(new EchangeIA(id++, LocalDateTime.of(2026, 12, 1, 12, 0), nom, "v3", BANC.version(), q.id(), q.enonce(),
                    q.fiche(), new ReponseIA("calcul", valeur, 1200, 2000, "{}", 1000, 200),
                    VERIFICATEUR.verifier(q.question(), q.fiche(), valeur), null));
        }
        return echanges;
    }

    static ResultatComparaison comparer(Map<String, List<EchangeIA>> parModele) {
        Map<ModeleIA, List<EchangeIA>> echanges = new LinkedHashMap<>();
        parModele.forEach((nom, liste) -> echanges.put(modele(nom), liste));
        return COMPARAISON.comparer(BANC, "v3", echanges);
    }

    // ------------------------------------------------------------------ statistiques

    @Test
    void intervalleDeWilson() {
        double z2 = StatistiquesIA.Z_95 * StatistiquesIA.Z_95;
        double[] parfait = StatistiquesIA.wilson(45, 45);
        assertEquals(45 / (45 + z2), parfait[0], 1e-12);          // 92,1 % : 45 sur 45 ne prouve pas 100 %
        assertEquals(1.0, parfait[1], 1e-12);
        double[] nul = StatistiquesIA.wilson(0, 45);
        assertEquals(0.0, nul[0], 1e-12);
        assertEquals(z2 / (45 + z2), nul[1], 1e-12);
        double[] moitie = StatistiquesIA.wilson(20, 40);
        assertEquals(0.5, (moitie[0] + moitie[1]) / 2, 1e-12);     // symétrique autour de 50 %
        assertTrue(StatistiquesIA.wilson(9, 9)[0] < StatistiquesIA.wilson(45, 45)[0]);   // moins de questions, moins sûr
        assertEquals(0.0, StatistiquesIA.wilson(0, 0)[0]);
        assertEquals(1.0, StatistiquesIA.wilson(0, 0)[1]);
    }

    @Test
    void testExactDeMcNemar() {
        assertEquals(1.0, StatistiquesIA.mcNemar(0, 0));
        assertEquals(1.0, StatistiquesIA.mcNemar(3, 3));
        assertEquals(0.0625, StatistiquesIA.mcNemar(5, 0), 1e-15);    // 2 / 2^5
        assertEquals(0.03125, StatistiquesIA.mcNemar(0, 6), 1e-15);   // 2 / 2^6 : significatif
        assertEquals(22 / 1024.0, StatistiquesIA.mcNemar(1, 9), 1e-15);
        assertEquals(StatistiquesIA.mcNemar(2, 7), StatistiquesIA.mcNemar(7, 2));
        assertTrue(StatistiquesIA.mcNemar(45, 0) < 1e-12);
    }

    // ------------------------------------------------------------------ diagnostic des erreurs

    @Test
    void fautesTypiquesReconnues() {
        FichePositions fiche = IA.fiche();      // physique 6 500 000 $, contrats -3 200 000 $, nette 3 300 000 $
        assertNull(diagnostic(QuestionFermee.EXPOSITION_NETTE, fiche, 3_300_000));
        assertEquals(DiagnosticErreur.Type.ARRONDI, diagnostic(QuestionFermee.EXPOSITION_NETTE, fiche, 3_300_000 * 1.005).type());
        assertEquals(DiagnosticErreur.Type.SIGNE_INVERSE, diagnostic(QuestionFermee.EXPOSITION_NETTE, fiche, -3_300_000).type());
        assertEquals(DiagnosticErreur.Type.SIGNE_INVERSE, diagnostic(QuestionFermee.CHOC_UNIFORME, fiche, 330_000).type());
        assertEquals(DiagnosticErreur.Type.ORDRE_DE_GRANDEUR, diagnostic(QuestionFermee.EXPOSITION_NETTE, fiche, 33_000_000).type());
        assertEquals(DiagnosticErreur.Type.POURCENTAGE, diagnostic(QuestionFermee.PART_COMPENSEE, fiche, 49.23).type());
        assertEquals(DiagnosticErreur.Type.CALCUL, diagnostic(QuestionFermee.EXPOSITION_NETTE, fiche, 1_234_567).type());
        assertEquals(DiagnosticErreur.Type.SIGNE_INVERSE, diagnostic(QuestionFermee.CONTRATS_A_AJOUTER, fiche, 41).type());

        DiagnosticErreur confusion = diagnostic(QuestionFermee.EXPOSITION_NETTE, fiche, 6_500_000);
        assertEquals(DiagnosticErreur.Type.AUTRE_QUESTION, confusion.type());
        assertEquals(QuestionFermee.EXPOSITION_PHYSIQUE, confusion.confondueAvec());
        assertEquals("Répond à une autre question (Exposition physique)", confusion.libelle());
    }

    static DiagnosticErreur diagnostic(QuestionFermee q, FichePositions fiche, double valeur) {
        return DiagnosticErreur.diagnostiquer(q, fiche, VERIFICATEUR.verifier(q, fiche, valeur));
    }

    @Test
    void leModeleQuiSeTrompeDeSigneEstDiagnostiqueSurToutLeBanc() {
        ResultatComparaison r = comparer(Map.of("signe", passer("signe", BANC.questions(), q -> -reference(q))));
        assertEquals(45, r.classement().get(0).erreurs(DiagnosticErreur.Type.SIGNE_INVERSE));
    }

    @Test
    void leModeleQuiRepondEnPourcentageEstDiagnostique() {
        ResultatComparaison r = comparer(Map.of("pourcent", passer("pourcent", BANC.questions(),
                q -> q.question().unite() == QuestionFermee.Unite.FRACTION ? reference(q) * 100 : reference(q))));
        ResultatComparaison.LigneModele l = r.classement().get(0);
        assertEquals(35, l.resultat().total().justes());
        assertEquals(10, l.erreurs(DiagnosticErreur.Type.POURCENTAGE));      // deux questions de part, cinq portefeuilles
    }

    @Test
    void leModeleQuiRepondToujoursLePhysiqueEstConfonduAvecCetteQuestion() {
        ResultatComparaison r = comparer(Map.of("physique", passer("physique", BANC.questions(), q -> q.fiche().physique())));
        ResultatComparaison.LigneModele l = r.classement().get(0);
        assertEquals(5, l.resultat().total().justes());
        long confondues = r.questions().stream().map(q -> q.parModele().get("physique").diagnostic())
                .filter(d -> d != null && d.confondueAvec() == QuestionFermee.EXPOSITION_PHYSIQUE).count();
        assertEquals(25, confondues);      // les cinq autres questions en dollars, sur chaque portefeuille
    }

    // ------------------------------------------------------------------ classement, paires, lecture croisée

    @Test
    void classementDesModelesDeControle() {
        Map<String, List<EchangeIA>> echanges = new LinkedHashMap<>();
        echanges.put("signe", passer("signe", BANC.questions(), q -> -reference(q)));
        echanges.put("approche", passer("approche", BANC.questions(), q -> reference(q) * 1.005));
        echanges.put("parfait", passer("parfait", BANC.questions(), ComparaisonModelesTest::reference));
        echanges.put("muet", List.of());

        ResultatComparaison r = comparer(echanges);

        assertEquals(List.of("parfait", "approche", "signe"), r.classement().stream().map(ResultatComparaison.LigneModele::nom).toList());
        ResultatComparaison.LigneModele parfait = r.classement().get(0);
        assertEquals(45, parfait.resultat().total().justes());
        assertEquals(1.0, parfait.tauxPosees());
        assertEquals(1.0, parfait.tauxNiveau(3));
        assertTrue(parfait.complet());
        assertEquals(45 * 0.0014, parfait.cout(), 1e-12);
        assertEquals(1.4, parfait.coutMilleQuestions(), 1e-12);
        assertEquals(0.0014, parfait.coutParJuste(), 1e-12);
        assertEquals(200, parfait.sortieMoyenne(), 1e-12);
        assertEquals(2000, parfait.dureeMoyenneMs(), 1e-12);
        assertEquals(45, r.classement().get(1).erreurs(DiagnosticErreur.Type.ARRONDI));

        assertEquals(3, r.paires().size());                      // le modèle sans réponse n'est pas classé
        ResultatComparaison.Paire tete = r.paires().get(0);
        assertEquals("parfait", tete.modeleA());
        assertEquals(45, tete.communes());
        assertEquals(45, tete.seulA());
        assertEquals(0, tete.seulB());
        assertTrue(tete.significative());
        ResultatComparaison.Paire queue = r.paires().get(2);     // approché contre signe : aucun n'a juste
        assertEquals(1.0, queue.pValeur());
        assertFalse(queue.significative());
        assertEquals(45, r.questions().size());
        assertEquals(1, r.questions().get(0).justes());
    }

    @Test
    void unPassagePartielEstClasseAvecPrudence() {
        List<QuestionBanc> neuf = BANC.ordreEquilibre().subList(0, 9);
        Map<String, List<EchangeIA>> echanges = new LinkedHashMap<>();
        echanges.put("pilote", passer("pilote", neuf, ComparaisonModelesTest::reference));                       // 9 sur 9
        echanges.put("complet", passer("complet", BANC.questions(), q -> q.question() == QuestionFermee.CHOC_DIFFERENCIE
                ? 0.0 : reference(q)));                                                                                   // 40 sur 45

        ResultatComparaison r = comparer(echanges);

        ResultatComparaison.LigneModele complet = r.classement().get(0);
        ResultatComparaison.LigneModele pilote = r.classement().get(1);
        assertEquals("complet", complet.nom());                  // 89 % sur 45 questions passe devant 100 % sur 9
        assertEquals(1.0, pilote.tauxPosees());
        assertEquals(9, pilote.posees());
        assertFalse(pilote.complet());
        assertEquals(36, pilote.resultat().total().sansReponse());
        assertTrue(pilote.icBas() < complet.icBas());
        assertEquals(9, r.paires().get(0).communes());           // McNemar sur les seules questions posées aux deux
    }

    @Test
    void lectureCroiseeDesReponses() {
        Map<String, List<EchangeIA>> echanges = new LinkedHashMap<>();
        echanges.put("a", passer("a", BANC.questions(), ComparaisonModelesTest::reference));
        echanges.put("b", passer("b", BANC.questions(), q -> q.question().niveau() == 3 ? -reference(q) : reference(q)));
        echanges.put("c", passer("c", BANC.questions(), q -> q.question().niveau() == 1 ? 0.0 : reference(q)));

        ResultatComparaison.Croisement c = comparer(echanges).croisement();

        assertEquals(45, c.questions());
        assertEquals(20, c.unanimes());                          // niveau 2 : tous justes
        assertEquals(20, c.unanimesJustes());
        assertEquals(1.0, c.fiabiliteUnanimite());
        assertEquals(45, c.voteJustes());                        // chaque fois, deux modèles sur trois ont juste
        assertEquals(0, c.sansMajorite());
        assertEquals(45, c.oracle());
        assertEquals("a", c.meilleur());
        assertEquals(45, c.meilleurSeul());
    }

    @Test
    void desModelesQuiSeTrompentEnsembleSontUnanimesEtFaux() {
        Map<String, List<EchangeIA>> echanges = new LinkedHashMap<>();
        echanges.put("a", passer("a", BANC.questions(), q -> -reference(q)));
        echanges.put("b", passer("b", BANC.questions(), q -> -reference(q)));
        echanges.put("c", passer("c", BANC.questions(), ComparaisonModelesTest::reference));
        ResultatComparaison.Croisement c = comparer(echanges).croisement();
        assertEquals(0, c.unanimes());
        assertEquals(0, c.voteJustes());                          // la majorité a tort
        assertEquals(45, c.oracle());

        Map<String, List<EchangeIA>> deux = new LinkedHashMap<>();
        deux.put("a", passer("a", BANC.questions(), q -> -reference(q)));
        deux.put("b", passer("b", BANC.questions(), q -> -reference(q)));
        ResultatComparaison.Croisement memeErreur = comparer(deux).croisement();
        assertEquals(45, memeErreur.unanimes());
        assertEquals(0, memeErreur.unanimesJustes());             // l'accord ne prouve pas la justesse
    }

    // ------------------------------------------------------------------ banc, catalogue, coût

    @Test
    void ordreEquilibreDuBanc() {
        List<QuestionBanc> ordre = BANC.ordreEquilibre();
        assertEquals(Set.copyOf(BANC.questions()), Set.copyOf(ordre));
        assertEquals(45, ordre.size());
        for (int tranche = 0; tranche < 5; tranche++) {
            List<QuestionBanc> neuf = ordre.subList(9 * tranche, 9 * tranche + 9);
            assertEquals(EnumSet.copyOf(QuestionFermee.valeurs(QuestionFermee.Famille.CALCUL)), neuf.stream().map(QuestionBanc::question)
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(QuestionFermee.class))));
            assertEquals(5, neuf.stream().map(QuestionBanc::portefeuille).distinct().count());
        }
    }

    @Test
    void catalogueEtEffortDeRaisonnement() {
        CatalogueModelesIA catalogue = new CatalogueModelesIA("01/01/2027", "test",
                List.of(new ModeleIA("gpt-5-nano", 0.05, 0.40, false, "note")));
        assertEquals("gpt-5-nano", CatalogueModelesIA.nomApi("gpt-5-nano@low"));
        assertEquals("low", CatalogueModelesIA.effort("gpt-5-nano@low").orElseThrow());
        assertTrue(CatalogueModelesIA.effort("gpt-5-nano").isEmpty());
        assertTrue(CatalogueModelesIA.effort("gpt-5-nano@").isEmpty());

        ModeleIA avecEffort = catalogue.trouver("gpt-5-nano@low").orElseThrow();
        assertEquals("gpt-5-nano@low", avecEffort.nom());          // un autre modèle pour le banc…
        assertEquals(0.40, avecEffort.prixSortie());               // … au tarif du modèle de base
        assertTrue(avecEffort.raisonnement());
        assertEquals(ModeleIA.SORTIE_ESTIMEE_RAISONNEMENT, avecEffort.sortieEstimee());

        ModeleIA inconnu = catalogue.ou("perso", 0.6);
        assertEquals(0.6, inconnu.prixEntree());
        assertEquals(0.6, inconnu.prixSortie());
        assertEquals(ModeleIA.SORTIE_ESTIMEE, inconnu.sortieEstimee());
    }

    @Test
    void coutExactOuPrudent() {
        ReponseIA detaillee = new ReponseIA("x", 1, 1200, 1, "{}", 1000, 200);
        ReponseIA ancienne = new ReponseIA("x", 1, 1200, 1, "{}");
        assertTrue(detaillee.detaillee());
        assertFalse(ancienne.detaillee());
        assertEquals(0.0014, TARIF.cout(detaillee), 1e-15);
        assertEquals(1200 * 2.0 / 1e6, TARIF.cout(ancienne), 1e-15);   // tout au prix de sortie : jamais sous-estimé
        assertEquals(0, TARIF.cout((ReponseIA) null));
    }
}
