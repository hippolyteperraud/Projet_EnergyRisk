package fr.insa.energyrisk.modele.domaine;

import static fr.insa.energyrisk.doubles.Marche.CL;
import static fr.insa.energyrisk.doubles.Marche.HO;
import static fr.insa.energyrisk.doubles.Marche.WTI;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.doubles.IA;
import fr.insa.energyrisk.doubles.Marche;
import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.StatutVerification;
import fr.insa.energyrisk.modele.domaine.ia.Verificateur;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Fiche des positions, questions fermées et vérificateur (D15, D16). */
class AnalysteIATest {

    static final Verificateur VERIFICATEUR = new Verificateur();
    /** WTI : 4 000 000 $ ; kérosène : 2 500 000 $ ; CL : -3 200 000 $. */
    final FichePositions fiche = IA.fiche();

    static FichePositions fiche(Position... positions) {
        return FichePositions.depuis(new Portefeuille(List.of(positions)), Marche.PRIX);
    }

    StatutVerification statut(QuestionFermee question, double valeur) {
        return VERIFICATEUR.verifier(question, fiche, valeur).statut();
    }

    // ------------------------------------------------------------------ ce que l'IA reçoit

    @Test
    @SuppressWarnings("unchecked")
    void lIANeRecoitQueLesPositionsEtPasLesExpositions() {
        Map<String, Object> contenu = fiche.contenu();
        assertEquals(Set.of("positions"), contenu.keySet());
        List<Map<String, Object>> lignes = (List<Map<String, Object>>) contenu.get("positions");
        assertEquals(3, lignes.size());
        for (Map<String, Object> ligne : lignes) {
            assertEquals(Set.of("instrument", "libelle", "type", "quantite", "unite", "taille", "prix"), ligne.keySet());
        }
        assertEquals("physique", lignes.get(0).get("type"));
        assertEquals("contrat", lignes.get(2).get("type"));
        assertEquals(1000.0, lignes.get(2).get("taille"));
        assertEquals(-40.0, lignes.get(2).get("quantite"));
    }

    @Test
    void ficheRelueEgaleALaFicheEnvoyee() {
        assertEquals(fiche, FichePositions.depuisContenu(fiche.contenu()));
    }

    // ------------------------------------------------------------------ bonnes réponses, à la main

    @Test
    void bonnesReponsesCalculeesALaMain() {
        assertEquals(6_500_000, QuestionFermee.EXPOSITION_PHYSIQUE.reference(fiche), 1e-6);
        assertEquals(-3_200_000, QuestionFermee.EXPOSITION_CONTRATS.reference(fiche), 1e-6);
        assertEquals(3_300_000, QuestionFermee.EXPOSITION_NETTE.reference(fiche), 1e-6);
        assertEquals(9_700_000, QuestionFermee.EXPOSITION_BRUTE.reference(fiche), 1e-6);
        assertEquals(4.0 / 9.7, QuestionFermee.PART_PLUS_GROSSE_POSITION.reference(fiche), 1e-12);
        assertEquals(3.2 / 6.5, QuestionFermee.PART_COMPENSEE.reference(fiche), 1e-12);
        assertEquals(-330_000, QuestionFermee.CHOC_UNIFORME.reference(fiche), 1e-6);
        assertEquals(-1_950_000 + 800_000, QuestionFermee.CHOC_DIFFERENCIE.reference(fiche), 1e-6);
        assertEquals(-41, QuestionFermee.CONTRATS_A_AJOUTER.reference(fiche));   // -3 300 000 / 80 000 = -41,25
    }

    @Test
    void leContratDeLaQuestionEstLePlusGrosDuPortefeuille() {
        FichePositions f = fiche(new Position(1, WTI, 1000), new Position(2, CL, -1), new Position(3, HO, -3));
        assertEquals("HO", f.contratPrincipal().instrument());
        assertTrue(QuestionFermee.CONTRATS_A_AJOUTER.enonce(f).contains("contrats HO"));
    }

    @Test
    void questionsSansObjetSurCesPositions() {
        FichePositions sansContrat = fiche(new Position(1, WTI, 1000), new Position(2, Marche.KEROSENE, 1000));
        assertFalse(QuestionFermee.EXPOSITION_CONTRATS.applicable(sansContrat));
        assertFalse(QuestionFermee.PART_COMPENSEE.applicable(sansContrat));
        assertFalse(QuestionFermee.CHOC_DIFFERENCIE.applicable(sansContrat));
        assertFalse(QuestionFermee.CONTRATS_A_AJOUTER.applicable(sansContrat));
        assertTrue(QuestionFermee.EXPOSITION_NETTE.applicable(sansContrat));

        FichePositions sansPhysique = fiche(new Position(1, CL, 1));
        assertFalse(QuestionFermee.EXPOSITION_PHYSIQUE.applicable(sansPhysique));
        assertFalse(QuestionFermee.PART_PLUS_GROSSE_POSITION.applicable(sansPhysique));   // une seule position : toujours 100 %
        assertTrue(QuestionFermee.EXPOSITION_CONTRATS.applicable(sansPhysique));

        assertFalse(QuestionFermee.EXPOSITION_NETTE.applicable(new FichePositions(List.of())));
    }

    @ParameterizedTest
    @EnumSource(QuestionFermee.class)
    void identifiantDUneQuestionRelu(QuestionFermee question) {
        assertEquals(question, QuestionFermee.depuisIdentifiant(question.name()));
        assertEquals(question, QuestionFermee.depuisIdentifiant("P3/" + question.name()));
    }

    // ------------------------------------------------------------------ verdict

    @Test
    void montantJusteAuCentimeSeulement() {
        double r = 3_300_000;
        assertEquals(StatutVerification.JUSTE, statut(QuestionFermee.EXPOSITION_NETTE, r));
        assertEquals(StatutVerification.JUSTE, statut(QuestionFermee.EXPOSITION_NETTE, r + 0.01));
        assertEquals(StatutVerification.JUSTE, statut(QuestionFermee.EXPOSITION_NETTE, r - 0.01));
        assertEquals(StatutVerification.APPROCHE, statut(QuestionFermee.EXPOSITION_NETTE, r + 0.02));
        assertEquals(StatutVerification.APPROCHE, statut(QuestionFermee.EXPOSITION_NETTE, r * 1.01));
        assertEquals(StatutVerification.FAUX, statut(QuestionFermee.EXPOSITION_NETTE, r * 1.011));
    }

    @Test
    void leSigneCompte() {
        assertEquals(StatutVerification.FAUX, statut(QuestionFermee.EXPOSITION_NETTE, -3_300_000));
        assertEquals(StatutVerification.FAUX, statut(QuestionFermee.CHOC_UNIFORME, 330_000));
        assertEquals(StatutVerification.FAUX, statut(QuestionFermee.CONTRATS_A_AJOUTER, 41));
    }

    @Test
    void partJusteAUnCentiemeDePointPres() {
        double r = 3.2 / 6.5;   // 0,492307...
        assertEquals(StatutVerification.JUSTE, statut(QuestionFermee.PART_COMPENSEE, 0.4923));
        assertEquals(StatutVerification.APPROCHE, statut(QuestionFermee.PART_COMPENSEE, 0.49));
        assertEquals(StatutVerification.FAUX, statut(QuestionFermee.PART_COMPENSEE, r * 100));   // 49,23 au lieu de 0,4923
    }

    @Test
    void nombreDeContratsExactOuAUnPres() {
        assertEquals(StatutVerification.JUSTE, statut(QuestionFermee.CONTRATS_A_AJOUTER, -41));
        assertEquals(StatutVerification.APPROCHE, statut(QuestionFermee.CONTRATS_A_AJOUTER, -42));
        assertEquals(StatutVerification.APPROCHE, statut(QuestionFermee.CONTRATS_A_AJOUTER, -41.25));
        assertEquals(StatutVerification.FAUX, statut(QuestionFermee.CONTRATS_A_AJOUTER, -43));
    }

    @Test
    void ecartsDeLaVerification() {
        var v = VERIFICATEUR.verifier(QuestionFermee.EXPOSITION_NETTE, fiche, 3_333_000);
        assertEquals(33_000, v.ecart(), 1e-6);
        assertEquals(0.01, v.ecartRelatif(), 1e-12);
    }

    @Test
    void bonneReponseNulle() {
        FichePositions neutre = fiche(new Position(1, WTI, 50_000), new Position(2, CL, -50));
        assertEquals(0, QuestionFermee.EXPOSITION_NETTE.reference(neutre), 1e-6);
        assertEquals(StatutVerification.JUSTE, VERIFICATEUR.verifier(QuestionFermee.EXPOSITION_NETTE, neutre, 0).statut());
        assertEquals(StatutVerification.FAUX, VERIFICATEUR.verifier(QuestionFermee.EXPOSITION_NETTE, neutre, 1).statut());
    }
}
