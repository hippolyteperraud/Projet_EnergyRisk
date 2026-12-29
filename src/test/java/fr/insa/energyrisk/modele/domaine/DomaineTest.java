package fr.insa.energyrisk.modele.domaine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.marche.ProduitPhysique;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DomaineTest {

    static final ProduitPhysique WTI = new ProduitPhysique("WTI", "Pétrole WTI", "baril", "DCOILWTICO", true);
    static final ProduitPhysique DIESEL_NY = new ProduitPhysique("DIESEL_NY", "Diesel NY", "gallon", "DDFUELNYH", false);
    static final ContratATerme CL = new ContratATerme("CL", "Contrat WTI", "baril", 1000, WTI);
    static final PrixCourants PRIX = new PrixCourants(Map.of(WTI, 80.0, CL, 80.0), Map.of());

    @Test
    void reglesDeSaisieDUnePosition() {
        assertThrows(ExceptionMetier.class, () -> new Position(0, WTI, 0));
        assertThrows(ExceptionMetier.class, () -> new Position(0, WTI, Double.NaN));
        assertThrows(ExceptionMetier.class, () -> new Position(0, CL, 1.5));
        assertThrows(ExceptionMetier.class, () -> new Position(0, DIESEL_NY, 10));
        assertTrue(new Position(0, CL, -3).estCouverture());
    }

    @Test
    void expositionsCalculeesALaMain() {
        // 50 000 barils à 80 $ ; vente de 40 contrats de 1 000 barils valorisés à 80 $
        Portefeuille p = new Portefeuille(List.of(new Position(1, WTI, 50_000), new Position(2, CL, -40)));
        assertEquals(4_000_000, p.expositionsPhysiques(PRIX).total(), 1e-9);
        assertEquals(-3_200_000, p.expositionsCouverture(PRIX).total(), 1e-9);
        Expositions x = p.expositionsPhysiques(PRIX).plus(p.expositionsCouverture(PRIX));
        assertArrayEquals(new double[] {4_000_000, -3_200_000}, x.vecteur(List.of(WTI, CL)), 1e-9);
        assertEquals(0, x.valeur(DIESEL_NY));
    }

    @Test
    void avecCouvertureRemplaceSeulementLaCouverture() {
        Portefeuille p = new Portefeuille(List.of(new Position(1, WTI, 50_000), new Position(2, CL, -40)));
        Portefeuille simule = p.avecCouverture(List.of(new Position(0, CL, -10)));
        assertEquals(-800_000, simule.expositionsCouverture(PRIX).total(), 1e-9);
        assertEquals(p.physiques(), simule.physiques());
    }

    @Test
    void prixAbsentEstUneErreurMetier() {
        PrixCourants vides = new PrixCourants(Map.of(), Map.of());
        assertThrows(ExceptionMetier.class, () -> new Position(1, WTI, 10).exposition(vides));
    }

    @Test
    void variationsCumuleesSurLHorizon() {
        MatriceVariations m = matrice(new double[][] {{0.10, 0.0}, {-0.10, 0.02}, {0.05, 0.01}});
        MatriceVariations deuxJours = m.cumulees(2);
        assertEquals(2, deuxJours.nombreObservations());
        assertEquals(LocalDate.of(2024, 1, 3), deuxJours.debut());
        assertEquals(1.1 * 0.9 - 1, deuxJours.colonne(WTI)[0], 1e-12);
        assertEquals(0.9 * 1.05 - 1, deuxJours.colonne(WTI)[1], 1e-12);
    }

    @Test
    void covarianceAMoyenneNulle() {
        MatriceVariations m = matrice(new double[][] {{0.01, 0.02}, {-0.01, 0.0}, {0.02, 0.01}});
        Covariance s = m.covariance();
        assertEquals((0.0001 + 0.0001 + 0.0004) / 3, s.variance(WTI), 1e-15);
        assertEquals((0.0002 + 0 + 0.0002) / 3, s.bloc(List.of(WTI), List.of(CL)).getEntry(0, 0), 1e-15);
        assertEquals(1.0, s.correlation(CL, CL), 1e-12);
        Expositions x = new Expositions(Map.of(WTI, 2.0, CL, -1.0));
        double attendu = 4 * s.variance(WTI) - 4 * s.bloc(List.of(WTI), List.of(CL)).getEntry(0, 0) + s.variance(CL);
        assertEquals(attendu, s.formeQuadratique(x), 1e-15);
    }

    @Test
    void parametresParDefautValidesEtBornes() {
        assertTrue(Parametres.parDefaut().valider().isEmpty());
        assertEquals(104, Parametres.parDefaut().fenetreCouvertureObservations());
        Parametres faux = new Parametres(0.9, 0, 100, Frequence.QUOTIDIENNE, 300, " ", -1, 0);
        assertEquals(7, faux.valider().size());
        Parametres quotidien = new Parametres(0.99, 1, 500, Frequence.QUOTIDIENNE, 104, "m", 1, 1);
        assertEquals(520, quotidien.fenetreCouvertureObservations());
    }

    private static MatriceVariations matrice(double[][] valeurs) {
        List<LocalDate> dates = List.of(LocalDate.of(2024, 1, 2), LocalDate.of(2024, 1, 3), LocalDate.of(2024, 1, 4));
        List<Instrument> instruments = List.of(WTI, CL);
        return new MatriceVariations(dates, instruments, valeurs, Frequence.QUOTIDIENNE);
    }
}
