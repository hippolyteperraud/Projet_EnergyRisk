package fr.insa.energyrisk.modele.domaine;

import static fr.insa.energyrisk.doubles.Marche.CL;
import static fr.insa.energyrisk.doubles.Marche.KEROSENE;
import static fr.insa.energyrisk.doubles.Marche.WTI;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.doubles.DepotMarcheMemoire;
import fr.insa.energyrisk.doubles.Marche;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.crise.CriseHistorique;
import fr.insa.energyrisk.modele.domaine.crise.ResultatCrise;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Crises historiques (D13, EF-C1). */
class CrisesTest {

    static final LocalDate DEBUT = LocalDate.of(2020, 3, 2);

    /** 12 jours : WTI baisse de 10 % puis remonte de 5 % en alternance ; CL suit le WTI à moitié. */
    static DepotMarcheMemoire marche() {
        List<LocalDate> dates = new ArrayList<>();
        double[][] valeurs = new double[12][];
        for (int t = 0; t < 12; t++) {
            dates.add(DEBUT.plusDays(t));
            double wti = t % 2 == 0 ? -0.10 : 0.05;
            valeurs[t] = new double[] {wti, 0.01, wti / 2};
        }
        List<Instrument> instruments = List.of(WTI, KEROSENE, CL);
        return Marche.depot().avecVariations(new MatriceVariations(dates, instruments, valeurs, Frequence.QUOTIDIENNE));
    }

    @Test
    void criseHistoriqueSansCouverture() {
        Expositions physique = new Expositions(Map.of(WTI, 1000.0));
        ResultatCrise r = new CriseHistorique("Test", DEBUT, DEBUT.plusDays(11))
                .evaluer(physique, new Expositions(Map.of()), marche());

        double cumul = Math.pow(0.9 * 1.05, 6) - 1;
        assertEquals(-1000 * cumul, r.perteFinaleSans(), 1e-9);
        assertEquals(r.perteFinaleSans(), r.perteFinaleAvec(), 1e-9);
        assertEquals(100, -r.trajectoireSans().get(0).valeur(), 1e-9);   // -10 % le premier jour
        assertEquals(12, r.observations());
        assertTrue(r.efficacite().isEmpty());                            // pas de couverture
        assertTrue(r.perteMaxSans() >= r.perteFinaleSans());
    }

    @Test
    void criseHistoriqueAvecCouverture() {
        Expositions physique = new Expositions(Map.of(WTI, 1000.0));
        Expositions couverture = new Expositions(Map.of(CL, -2000.0));   // CL varie de moitié : couverture parfaite
        ResultatCrise r = new CriseHistorique("Test", DEBUT, DEBUT.plusDays(11)).evaluer(physique, couverture, marche());

        assertEquals(1.0, r.efficacite().orElseThrow(), 1e-12);          // variations quotidiennes compensées
        assertEquals(0, r.trajectoireAvec().get(0).valeur(), 1e-9);
        assertTrue(Math.abs(r.perteFinaleAvec()) < Math.abs(r.perteFinaleSans()));
        assertEquals(2, r.pertesParPosition().size());
        double somme = r.pertesParPosition().stream().mapToDouble(p -> p.perte()).sum();
        assertEquals(r.perteFinaleAvec(), somme, 1e-9);
    }

    @Test
    void periodeTropCourteOuInvalide() {
        Expositions physique = new Expositions(Map.of(WTI, 1000.0));
        CriseHistorique courte = new CriseHistorique("Courte", DEBUT, DEBUT.plusDays(5));
        assertEquals("CRISE_COURTE", assertThrows(ExceptionMetier.class,
                () -> courte.evaluer(physique, new Expositions(Map.of()), marche())).getCode());
        assertThrows(ExceptionMetier.class, () -> new CriseHistorique("Inversée", DEBUT, DEBUT.minusDays(1)));
    }

    @Test
    void quatreCrisesPredefinies() {
        List<CriseHistorique> crises = CriseHistorique.predefinies();
        assertEquals(4, crises.size());
        assertEquals(LocalDate.of(2008, 7, 3), crises.get(0).getDebut());
        assertEquals(LocalDate.of(2022, 6, 30), crises.get(3).getFin());
    }
}
