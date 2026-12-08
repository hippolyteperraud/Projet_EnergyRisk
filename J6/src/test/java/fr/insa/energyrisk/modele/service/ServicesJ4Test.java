package fr.insa.energyrisk.modele.service;

import static fr.insa.energyrisk.doubles.Marche.CATALOGUE;
import static fr.insa.energyrisk.doubles.Marche.CL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.doubles.DepotMarcheMemoire;
import fr.insa.energyrisk.doubles.DepotPortefeuilleMemoire;
import fr.insa.energyrisk.doubles.Marche;
import fr.insa.energyrisk.doubles.Synthetique;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.couverture.ComparaisonCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.CouvertureNaive;
import fr.insa.energyrisk.modele.domaine.couverture.EvaluateurCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.EvaluationStrategie;
import fr.insa.energyrisk.modele.domaine.couverture.MeilleurContrat;
import fr.insa.energyrisk.modele.domaine.couverture.SansCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.VarianceMinimale;
import fr.insa.energyrisk.modele.domaine.risque.MethodeHistorique;
import fr.insa.energyrisk.modele.domaine.risque.MethodeParametrique;
import fr.insa.energyrisk.modele.domaine.risque.MethodeRisque;
import fr.insa.energyrisk.modele.domaine.risque.ResultatRisque;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Services du jalon J4 (risque et couverture) sur des doubles en mémoire. */
class ServicesJ4Test {

    final DepotMarcheMemoire marche = Synthetique.depot();
    final DepotPortefeuilleMemoire portefeuilles = new DepotPortefeuilleMemoire();
    final ServiceParametres parametres = new ServiceParametres(portefeuilles);
    final List<MethodeRisque> methodes = List.of(new MethodeHistorique(), new MethodeParametrique());
    final ServiceRisque risque = new ServiceRisque(marche, portefeuilles, parametres, methodes);
    final ServiceCouverture couverture = new ServiceCouverture(marche, portefeuilles, parametres,
            List.of(new SansCouverture(), new CouvertureNaive(() -> CATALOGUE), new MeilleurContrat(), new VarianceMinimale()),
            new EvaluateurCouverture(), methodes.get(0));
    final ServicePositions positions = new ServicePositions(portefeuilles, marche);

    @Test
    void risqueDesDeuxMethodesSurLaFenetreDesParametres() {
        positions.ajouter("WTI", 50_000);
        positions.ajouter("CL", -25);
        List<ResultatRisque> resultats = risque.mesurer();
        assertEquals(List.of("Historique", "Paramétrique"), resultats.stream().map(ResultatRisque::methode).toList());
        assertEquals(500, resultats.get(0).observations());   // fenêtre de risque par défaut
        assertTrue(resultats.get(0).var() > 0 && resultats.get(1).var() > 0);
    }

    @Test
    void couvertureParfaiteRisqueNul() {
        positions.ajouter("WTI", 50_000);    // 4 000 000 $
        positions.ajouter("CL", -50);        // -4 000 000 $, et WTI identique à CL
        assertEquals(0, risque.mesurer().get(1).var(), 1e-6);
        assertEquals(1.0, couverture.efficaciteActuelle().orElseThrow(), 1e-9);
    }

    @Test
    void portefeuilleVideOuDonneesInsuffisantes() {
        assertEquals("PORTEFEUILLE_VIDE", assertThrows(ExceptionMetier.class, risque::mesurer).getCode());
        positions.ajouter("WTI", 1000);
        DepotMarcheMemoire sansDonnees = Marche.depot();
        ServiceRisque risqueSansDonnees = new ServiceRisque(sansDonnees, portefeuilles, parametres, methodes);
        assertEquals("FENETRE_COURTE", assertThrows(ExceptionMetier.class, risqueSansDonnees::mesurer).getCode());
    }

    @Test
    void comparaisonDesQuatreStrategiesSurLaMemeFenetre() {
        positions.ajouter("KEROSENE", 1_000_000);
        ComparaisonCouverture c = couverture.comparer();

        assertEquals(4, c.evaluations().size());
        assertEquals(104, c.observations());
        assertEquals(Frequence.HEBDOMADAIRE, c.frequence());
        EvaluationStrategie sans = c.evaluations().get(0);
        EvaluationStrategie vm = c.evaluations().get(3);
        assertEquals("Variance minimale", vm.proposition().strategie());
        assertTrue(vm.proposition().efficacite() > 0.98);
        assertTrue(vm.historique().var() < sans.historique().var());
        assertEquals(sans.historique().observations(), vm.historique().observations());   // même fenêtre
    }

    private void reglerCouverture(Frequence frequence, int semaines) {
        Parametres p = Parametres.parDefaut();
        parametres.enregistrer(new Parametres(p.confiance(), p.horizonJours(), p.fenetreRisqueJours(), frequence, semaines,
                p.modeleIA(), p.tarifMillionJetons(), p.budgetJetons()));
    }

    @Test
    void frequenceEtFenetreLuesDansLesParametres() {
        positions.ajouter("WTI", 50_000);
        reglerCouverture(Frequence.QUOTIDIENNE, 100);
        assertEquals(500, couverture.comparer().observations());
        reglerCouverture(Frequence.QUOTIDIENNE, 52);
        assertEquals(260, couverture.comparer().observations());
    }

    @Test
    void sansPositionPhysiqueRienACouvrir() {
        positions.ajouter("CL", -1);
        assertEquals("AUCUN_PHYSIQUE", assertThrows(ExceptionMetier.class, couverture::comparer).getCode());
    }

    @Test
    void sansContratAucuneCouvertureActuelleEtToutEstAFaire() {
        positions.ajouter("KEROSENE", 1_000_000);
        ComparaisonCouverture c = couverture.comparer();

        assertNull(c.actuelle());
        assertEquals(2_500_000, c.expositionPhysique(), 1e-6);
        assertEquals(0, c.expositionCouverture());
        assertEquals(c.meilleure().proposition().positions().size(), c.ajustements().size());
    }

    @Test
    void couvertureActuelleComparee() {
        positions.ajouter("WTI", 50_000);    // 4 000 000 $
        positions.ajouter("CL", -30);        // -2 400 000 $
        ComparaisonCouverture c = couverture.comparer();

        assertEquals("Votre couverture actuelle", c.actuelle().proposition().strategie());
        assertEquals(-2_400_000, c.expositionCouverture(), 1e-6);
        assertEquals(couverture.efficaciteActuelle().orElseThrow(), c.actuelle().proposition().efficacite(), 1e-9);
        assertTrue(c.actuelle().historique().var() < c.sans().historique().var());
        assertEquals(1.0, c.meilleure().proposition().efficacite(), 1e-9);   // WTI identique à CL : 50 contrats
        assertEquals(List.of(new ComparaisonCouverture.Ajustement(CL, -20)), c.ajustements());   // de -30 à -50
    }

    @Test
    void couvertureDejaLaMeilleureRienAChanger() {
        positions.ajouter("WTI", 50_000);
        positions.ajouter("CL", -50);
        ComparaisonCouverture c = couverture.comparer();
        assertTrue(c.ajustements().isEmpty());
        assertEquals("Votre couverture actuelle", c.meilleure().proposition().strategie());   // à égalité, rien à changer
    }

    @Test
    void rienNEstModifieParLaComparaison() {
        positions.ajouter("WTI", 50_000);
        positions.ajouter("CL", -30);
        couverture.comparer();
        assertEquals(-30, positions.portefeuille().couvertures().get(0).getQuantite());
    }

    @Test
    void efficaciteActuelleVideSansCouverture() {
        assertTrue(couverture.efficaciteActuelle().isEmpty());
        positions.ajouter("WTI", 1000);
        assertTrue(couverture.efficaciteActuelle().isEmpty());
    }

    @Test
    void correlationsDesInstrumentsDetenus() {
        positions.ajouter("WTI", 1000);
        positions.ajouter("HO", 1);
        assertEquals(2, risque.correlations().instruments().size());
    }
}
