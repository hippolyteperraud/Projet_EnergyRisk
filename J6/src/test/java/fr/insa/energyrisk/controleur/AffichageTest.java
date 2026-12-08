package fr.insa.energyrisk.controleur;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Formats français : montants au centime, pourcentages, prix, saisies. */
class AffichageTest {

    /** Le séparateur de milliers français est une espace insécable. */
    private static String net(String texte) {
        return texte.replaceAll("[\\u00a0\\u202f]", " ");
    }

    @Test
    void montantsAuCentime() {
        assertEquals("60,15 $", Affichage.dollars(60.145));
        assertEquals("5,00 $", Affichage.dollars(5));
        assertEquals("5 168 500,00 $", net(Affichage.dollars(5_168_500)));
        assertEquals("-3,20 $", Affichage.dollars(-3.2));
        assertEquals("0,00 $", Affichage.dollars(-0.001));
        assertEquals("–", Affichage.dollars(Double.NaN));
    }

    @Test
    void pourcentagesEtDecimalesFixes() {
        assertEquals("86,34 %", Affichage.pourcentage(0.86341));
        assertEquals("100,00 %", Affichage.pourcentage(1));
        assertEquals("-41,00 %", Affichage.pourcentage(-0.41));
        assertEquals("–", Affichage.pourcentage(Double.NaN));
        assertEquals("1,0000", Affichage.decimales(1, 4));
        assertEquals("0,6171", Affichage.decimales(0.61706, 4));
    }

    @Test
    void prixAuMoinsAuCentimeSansPerdreSesDecimales() {
        assertEquals("103,37", Affichage.prix(103.37));
        assertEquals("1,203", Affichage.prix(1.203));
        assertEquals("4,40", Affichage.prix(4.4));
        assertEquals("-36,98", Affichage.prix(-36.98));
        assertEquals("–", Affichage.prix(Double.NaN));
    }

    @Test
    void chaqueClasseDeLHistogrammeASonLibelle() {
        assertEquals(30, HistogrammePertes.nombreClasses(1_000_000));
        assertEquals(30, HistogrammePertes.nombreClasses(12.5));      // portefeuille de 60 $
        assertEquals(5, HistogrammePertes.nombreClasses(0.10));
        assertEquals(1, HistogrammePertes.nombreClasses(0));
        for (double etendue : List.of(12.5, 0.6, 0.1, 0.03)) {
            int classes = HistogrammePertes.nombreClasses(etendue);
            double largeur = etendue / classes;
            Set<String> libelles = new HashSet<>();
            for (int c = 0; c < classes; c++) {
                libelles.add(Affichage.dollars(-1.234 + (c + 0.5) * largeur));
            }
            assertEquals(classes, libelles.size(), "étendue " + etendue);
        }
    }

    @Test
    void lesTraitsDeVaRSePlacentSurLAxeDesClasses() {
        // 10 classes de largeur 10 à partir de -50 : centres de -45 à 45, affichés de x = 0 à x = 90
        assertEquals(0, HistogrammePertes.abscisse(-45, -50, 10, 0, 90, 10), 1e-9);
        assertEquals(90, HistogrammePertes.abscisse(45, -50, 10, 0, 90, 10), 1e-9);
        assertEquals(50, HistogrammePertes.abscisse(5, -50, 10, 0, 90, 10), 1e-9);
        assertEquals(12, HistogrammePertes.abscisse(3, 3, 0, 12, 12, 1), 1e-9);     // une seule classe
    }

    @Test
    void efficaciteNegativeExpliquee() {
        assertEquals("87,88 %", Affichage.efficacite(0.8788));
        assertEquals("–", Affichage.efficacite(Double.NaN));
        assertEquals("-41 674,83 % (risque aggravé, écart type × 20,44)", net(Affichage.efficacite(-416.7483)));
    }

    @Test
    void lectureDesSaisies() {
        assertEquals(-30, Affichage.lireNombre("-30"));
        assertEquals(1000.5, Affichage.lireNombre("1 000,5"));
        assertEquals(2.5, Affichage.lireNombre("2.5"));
        assertTrue(Double.isNaN(Affichage.lireNombre("abc")));
        assertTrue(Double.isNaN(Affichage.lireNombre(" ")));
    }

    @Test
    void champEntierIgnoreUneSaisieIllisibleEtRespecteSesBornes() {
        assertEquals(150, Affichage.entierBorne("150", 52, 260, 104));
        assertEquals(52, Affichage.entierBorne("10", 52, 260, 104));
        assertEquals(260, Affichage.entierBorne("999", 52, 260, 104));
        assertEquals(104, Affichage.entierBorne("abc", 52, 260, 104));
        assertEquals(104, Affichage.entierBorne("", 52, 260, 104));
    }
}
