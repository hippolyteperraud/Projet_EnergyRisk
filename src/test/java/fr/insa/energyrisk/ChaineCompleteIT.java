package fr.insa.energyrisk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import fr.insa.energyrisk.infra.BaseSQLite;
import fr.insa.energyrisk.modele.domaine.couverture.ComparaisonCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.EvaluationStrategie;
import fr.insa.energyrisk.modele.domaine.crise.CriseHistorique;
import fr.insa.energyrisk.modele.domaine.crise.ResultatCrise;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.StatutVerification;
import fr.insa.energyrisk.modele.domaine.risque.ResultatRisque;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Chaîne complète, avec l'assemblage réel de l'application (App.creerServices) :
 * pipeline Python (API simulées, 2020-2021) -> base SQLite -> dépôts Java -> services.
 */
class ChaineCompleteIT {

    @TempDir
    static Path dossier;

    static BaseSQLite base;
    Services services;

    @BeforeAll
    static void remplir() throws Exception {
        assumeTrue(BaseSimulee.pythonDisponible(), "interpréteur Python introuvable");
        base = BaseSimulee.remplir(dossier);
    }

    @BeforeEach
    void viderLePortefeuille() {
        services = App.creerServices(base, dossier.resolve("energyrisk.db"), new ModeleSimule());
        services.positions().portefeuille().positions().forEach(p -> services.positions().supprimer(p.getId()));
    }

    @Test
    void risqueEtCouvertureSurLesDonneesDuPipeline() {
        services.positions().ajouter("WTI", 50_000);
        services.positions().ajouter("KEROSENE", 1_000_000);

        java.util.List<ResultatRisque> resultats = services.risque().mesurer();
        assertEquals(500, resultats.get(0).observations());
        assertTrue(resultats.get(0).var() > 0 && resultats.get(0).cvar() >= resultats.get(0).var());

        ComparaisonCouverture c = services.couverture().comparer();
        assertEquals(104, c.observations());
        EvaluationStrategie sans = c.evaluations().get(0);
        EvaluationStrategie vm = c.evaluations().get(3);
        assertTrue(vm.proposition().efficacite() > 0.5, "efficacité " + vm.proposition().efficacite());
        assertTrue(vm.historique().cvar() < sans.historique().cvar());

        assertTrue(vm.historique().var() < resultats.get(0).var());
        assertTrue(services.positions().portefeuille().couvertures().isEmpty());   // la comparaison n'écrit rien
    }

    @Test
    void correlationsDesInstrumentsDetenus() {
        services.positions().ajouter("WTI", 1000);
        services.positions().ajouter("CL", -1);
        var correlations = services.risque().correlations();
        assertTrue(correlations.correlation(correlations.instruments().get(0), correlations.instruments().get(1)) > 0.95,
                "WTI et CL suivent le même prix");
    }

    @Test
    void criseDe2020AvecEtSansCouverture() {
        services.positions().ajouter("WTI", 50_000);
        services.positions().ajouter("CL", -40);
        CriseHistorique covid = services.crises().crisesPredefinies().get(2);

        ResultatCrise r = services.crises().evaluer(covid);

        assertTrue(r.observations() >= 40, "jours cotés : " + r.observations());
        assertTrue(r.efficacite().orElseThrow() > 0.3);
        assertEquals(r.observations(), r.trajectoireAvec().size());
    }

    @Test
    void analysteIAEtBancDEssaiAvecUnModeleSimule() {
        services.positions().ajouter("WTI", 50_000);
        services.positions().ajouter("KEROSENE", 1_000_000);
        services.positions().ajouter("CL", -40);

        var fiche = services.analyste().fiche();
        var juste = services.analyste().poser(QuestionFermee.EXPOSITION_NETTE);
        assertEquals(StatutVerification.JUSTE, juste.verification().statut());
        assertEquals(fiche.nette(), juste.verification().reference(), 1e-6);
        var retrouvee = services.analyste().reponsesConservees(fiche).get(QuestionFermee.EXPOSITION_NETTE);
        assertEquals(juste.reponse().valeur(), retrouvee.reponse().valeur());

        var resultat = services.banc().lancer(avancement -> { });
        assertEquals(45, resultat.total().questions());
        assertEquals(45, resultat.total().justes());
        assertEquals(0, services.banc().restants());
        assertEquals(resultat.total(), services.banc().recalculer().total());
        assertEquals(2, services.banc().exporter(dossier.resolve("banc")).size());
    }

    @Test
    void comparaisonDeDeuxModelesSimules() {
        var bilan = services.comparaison().lancer(java.util.List.of("gpt-4o-mini", "gpt-6-luna"), 9, 0.50, avancement -> { });
        var r = services.comparaison().comparer();
        assertTrue(bilan.depense() < 0.50);
        assertEquals(2, r.classement().size());
        assertTrue(r.classement().stream().allMatch(l -> l.posees() >= 9 && l.tauxPosees() == 1.0));
        assertEquals(1.0, r.croisement().fiabiliteUnanimite());
        assertEquals(4, services.comparaison().exporter(dossier.resolve("comparaison")).size());
        assertEquals("gpt-4o-mini", services.parametres().lire().modeleIA());     // la comparaison ne change pas le modèle
    }
}
