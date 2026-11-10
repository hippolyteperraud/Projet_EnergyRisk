package fr.insa.energyrisk.controleur;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
