package fr.insa.energyrisk.modele.domaine;

import static fr.insa.energyrisk.doubles.Marche.CATALOGUE;
import static fr.insa.energyrisk.doubles.Marche.CL;
import static fr.insa.energyrisk.doubles.Marche.HO;
import static fr.insa.energyrisk.doubles.Marche.KEROSENE;
import static fr.insa.energyrisk.doubles.Marche.PRIX;
import static fr.insa.energyrisk.doubles.Marche.WTI;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.doubles.Synthetique;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.couverture.CouvertureNaive;
import fr.insa.energyrisk.modele.domaine.couverture.EvaluateurCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.MeilleurContrat;
import fr.insa.energyrisk.modele.domaine.couverture.PropositionCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.SansCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.VarianceMinimale;
import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import fr.insa.energyrisk.modele.domaine.risque.Contribution;
import fr.insa.energyrisk.modele.domaine.risque.MethodeHistorique;
import fr.insa.energyrisk.modele.domaine.risque.MethodeParametrique;
import fr.insa.energyrisk.modele.domaine.risque.ParametresRisque;
import fr.insa.energyrisk.modele.domaine.risque.ResultatRisque;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.commons.math3.distribution.NormalDistribution;
import org.junit.jupiter.api.Test;

/** Risque (D11) et couverture (D12) sur des cas à solution connue (document 1, EF-R et EF-H). */
class RisqueCouvertureTest {

    static final ParametresRisque P99 = new ParametresRisque(0.99, 1, 500);
    static final EvaluateurCouverture EVALUATEUR = new EvaluateurCouverture();

    // ------------------------------------------------------------------ risque

    @Test
    void varHistoriqueEgaleAuQuantileConnu() {
        // 101 variations de -5 % à +5 % par pas de 0,1 % ; 100 $ exposés : pertes de -5 à +5 $
        MatriceVariations m = colonne(WTI, 101, k -> (k - 50) / 1000.0);
        ResultatRisque r = new MethodeHistorique().calculer(new Expositions(Map.of(WTI, 100.0)), m, P99);
        assertEquals(4.9, r.var(), 1e-12);            // quantile 0,99 : 99e valeur sur 0..100
        assertEquals((4.9 + 5.0) / 2, r.cvar(), 1e-12);
        assertEquals(101, r.pertes().length);
        assertEquals(101, r.observations());
    }

    @Test
    void varHistoriqueInterpoleEntreDeuxPertes() {
        MatriceVariations m = colonne(WTI, 11, k -> -k / 100.0);    // pertes 0, 1, ..., 10 $
        ResultatRisque r = new MethodeHistorique().calculer(new Expositions(Map.of(WTI, 100.0)), m,
                new ParametresRisque(0.95, 1, 500));
        assertEquals(9.5, r.var(), 1e-12);                          // position 9,5 : entre 9 et 10
        assertEquals(10, r.cvar(), 1e-12);
    }

    @Test
    void varHistoriqueSurUnHorizonDePlusieursJours() {
        MatriceVariations m = colonne(WTI, 3, k -> -0.1);
        ResultatRisque r = new MethodeHistorique().calculer(new Expositions(Map.of(WTI, 100.0)), m,
                new ParametresRisque(0.99, 2, 500));
        assertEquals(100 * (1 - 0.9 * 0.9), r.var(), 1e-12);
        assertEquals(2, r.pertes().length);
    }

    @Test
    void varParametriqueDUnInstrument() {
        MatriceVariations m = Synthetique.variations(Frequence.QUOTIDIENNE, 500, 3);
        double exposition = 1_000_000;
        ResultatRisque r = new MethodeParametrique().calculer(new Expositions(Map.of(CL, exposition)), m,
                new ParametresRisque(0.99, 4, 500));
        double sigma = m.covariance().ecartType(CL);
        double z = new NormalDistribution().inverseCumulativeProbability(0.99);
        assertEquals(z * sigma * Math.sqrt(4) * exposition, r.var(), 1e-6);
        double phi = new NormalDistribution().density(z);
        assertEquals(sigma * 2 * exposition * phi / 0.01, r.cvar(), 1e-6);
        assertTrue(r.pertes().length == 0);
    }

    @Test
    void sommeDesContributionsEgaleLaCvar() {
        MatriceVariations m = Synthetique.variations(Frequence.QUOTIDIENNE, 500, 4);
        Expositions x = new Expositions(Map.of(WTI, 4_000_000.0, KEROSENE, 2_500_000.0, CL, -3_200_000.0));
        for (var methode : List.of(new MethodeHistorique(), new MethodeParametrique())) {
            ResultatRisque r = methode.calculer(x, m, new ParametresRisque(0.95, 3, 500));
            double somme = r.contributions().stream().mapToDouble(Contribution::valeur).sum();
            assertEquals(r.cvar(), somme, 1e-6 * r.cvar(), methode.nom());
            assertEquals(1.0, r.contributions().stream().mapToDouble(Contribution::part).sum(), 1e-9);
            assertTrue(r.cvar() >= r.var(), methode.nom());
        }
    }

    @Test
    void correlationsSymetriquesDeDiagonaleUn() {
        Covariance c = Synthetique.variations(Frequence.QUOTIDIENNE, 500, 5).covariance();
        var corr = c.matriceCorrelation();
        for (int i = 0; i < corr.getRowDimension(); i++) {
            assertEquals(1.0, corr.getEntry(i, i), 1e-12);
            for (int j = 0; j < corr.getColumnDimension(); j++) {
                assertEquals(corr.getEntry(i, j), corr.getEntry(j, i), 1e-12);
            }
        }
        assertEquals(1.0, c.correlation(WTI, CL), 1e-12);   // WTI identique à CL
    }

    // ------------------------------------------------------------------ couverture

    @Test
    void varianceMinimaleExacteSurDonneesConnues() {
        // KEROSENE = 0,5 CL + 0,8 HO : G* = -(0,5 ; 0,8) x E, efficacité 100 %
        Covariance cov = Synthetique.variations(Frequence.HEBDOMADAIRE, 300, 6).covariance();
        Expositions physique = new Expositions(Map.of(KEROSENE, 2_500_000.0));
        Expositions g = new VarianceMinimale().expositionsCibles(physique, List.of(CL, HO), cov);
        assertEquals(-1_250_000, g.valeur(CL), 1e-3);
        assertEquals(-2_000_000, g.valeur(HO), 1e-3);
    }

    @Test
    void nombreEntierDeContratsALArrondiPres() {
        Covariance cov = Synthetique.variations(Frequence.HEBDOMADAIRE, 300, 7).covariance();
        Expositions physique = new Expositions(Map.of(KEROSENE, 2_500_000.0));
        PropositionCouverture p = EVALUATEUR.evaluer(new VarianceMinimale(), physique, List.of(CL, HO), cov, PRIX);
        // CL : -1 250 000 / (1 000 x 80) = -15,6 -> -16 ; HO : -2 000 000 / (42 000 x 2,4) = -19,8 -> -20
        assertEquals(List.of(-16.0, -20.0), p.positions().stream().map(x -> x.getQuantite()).toList());
        assertTrue(p.efficacite() > 0.99 && p.efficacite() <= 1.0, "efficacité après arrondi " + p.efficacite());
    }

    @Test
    void produitIdentiqueAuContratCouvertA100Pourcent() {
        Covariance cov = Synthetique.variations(Frequence.HEBDOMADAIRE, 300, 8).covariance();
        Expositions physique = new Expositions(Map.of(WTI, 4_000_000.0));    // 50 contrats exactement
        for (var strategie : List.of(new CouvertureNaive(() -> CATALOGUE), new MeilleurContrat(), new VarianceMinimale())) {
            PropositionCouverture p = EVALUATEUR.evaluer(strategie, physique, List.of(CL, HO), cov, PRIX);
            assertEquals(1.0, p.efficacite(), 1e-9, strategie.nom());
            assertEquals(-50.0, p.positions().get(0).getQuantite(), strategie.nom());
            assertEquals(0.0, p.risqueBase().get(0).ecartTypeResiduel(), 1e-6, strategie.nom());
        }
    }

    @Test
    void sansCouvertureEfficaciteNulle() {
        Covariance cov = Synthetique.variations(Frequence.HEBDOMADAIRE, 300, 9).covariance();
        Expositions physique = new Expositions(Map.of(WTI, 4_000_000.0));
        PropositionCouverture p = EVALUATEUR.evaluer(new SansCouverture(), physique, List.of(CL), cov, PRIX);
        assertTrue(p.positions().isEmpty());
        assertEquals(0, p.efficacite(), 1e-12);
        RisqueBaseAttendu.egal(p, cov);
    }

    @Test
    void naiveIgnoreUnProduitDontLeContratNEstPasAutorise() {
        Covariance cov = Synthetique.variations(Frequence.HEBDOMADAIRE, 300, 10).covariance();
        Expositions physique = new Expositions(Map.of(WTI, 4_000_000.0, KEROSENE, 2_500_000.0));
        Expositions g = new CouvertureNaive(() -> CATALOGUE).expositionsCibles(physique, List.of(CL), cov);
        assertEquals(List.of(CL), g.instruments());
        assertEquals(-4_000_000, g.valeur(CL), 1e-9);
    }

    @Test
    void meilleurContratChoisitLaPlusForteCorrelation() {
        Covariance cov = Synthetique.variations(Frequence.HEBDOMADAIRE, 300, 11).covariance();
        Expositions physique = new Expositions(Map.of(KEROSENE, 1_000_000.0));
        Expositions g = new MeilleurContrat().expositionsCibles(physique, List.of(CL, HO), cov);
        assertEquals(List.of(HO), g.instruments());   // 0,8 HO pèse plus que 0,5 CL
        double hEtoile = cov.bloc(List.of(KEROSENE), List.of(HO)).getEntry(0, 0) / cov.variance(HO);
        assertEquals(-hEtoile * 1_000_000, g.valeur(HO), 1e-6);
    }

    @Test
    void contratsIdentiquesMatriceSinguliere() {
        ContratATerme clBis = new ContratATerme("CL_BIS", "Copie de CL", "baril", 1000, WTI);
        MatriceVariations base = Synthetique.variations(Frequence.HEBDOMADAIRE, 100, 12);
        List<Instrument> instruments = new ArrayList<>(base.instruments());
        instruments.add(clBis);
        double[][] valeurs = new double[base.nombreObservations()][];
        for (int t = 0; t < valeurs.length; t++) {
            valeurs[t] = new double[instruments.size()];
            for (int j = 0; j < base.instruments().size(); j++) {
                valeurs[t][j] = base.colonne(base.instruments().get(j))[t];
            }
            valeurs[t][instruments.size() - 1] = valeurs[t][3];   // CL_BIS = CL
        }
        Covariance cov = new MatriceVariations(base.dates(), instruments, valeurs, Frequence.HEBDOMADAIRE).covariance();
        ExceptionMetier e = assertThrows(ExceptionMetier.class, () -> new VarianceMinimale()
                .expositionsCibles(new Expositions(Map.of(WTI, 1.0)), List.of(CL, clBis), cov));
        assertEquals("MATRICE_SINGULIERE", e.getCode());
    }

    /** Sans couverture, l'écart type résiduel est celui du produit seul. */
    static final class RisqueBaseAttendu {
        static void egal(PropositionCouverture p, Covariance cov) {
            p.risqueBase().forEach(r -> assertEquals(r.ecartTypeNonCouvert(), r.ecartTypeResiduel(), 1e-9));
            p.risqueBase().forEach(r -> assertEquals(cov.ecartType(r.produit()) * 4_000_000, r.ecartTypeNonCouvert(), 1e-6));
        }
    }

    private static MatriceVariations colonne(Instrument instrument, int n, java.util.function.IntToDoubleFunction f) {
        List<LocalDate> dates = new ArrayList<>();
        double[][] valeurs = new double[n][1];
        for (int k = 0; k < n; k++) {
            dates.add(LocalDate.of(2020, 1, 1).plusDays(k));
            valeurs[k][0] = f.applyAsDouble(k);
        }
        return new MatriceVariations(dates, List.of(instrument), valeurs, Frequence.QUOTIDIENNE);
    }
}
