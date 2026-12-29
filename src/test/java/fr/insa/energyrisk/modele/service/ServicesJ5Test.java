package fr.insa.energyrisk.modele.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import fr.insa.energyrisk.doubles.DepotMarcheMemoire;
import fr.insa.energyrisk.doubles.DepotPortefeuilleMemoire;
import fr.insa.energyrisk.doubles.Synthetique;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.crise.CriseHistorique;
import fr.insa.energyrisk.modele.domaine.crise.ResultatCrise;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Services du jalon J5 (crises) sur des doubles en mémoire. */
class ServicesJ5Test {

    final DepotMarcheMemoire marche = Synthetique.depot();
    final DepotPortefeuilleMemoire portefeuilles = new DepotPortefeuilleMemoire();
    final ServiceCrises crises = new ServiceCrises(marche, portefeuilles);
    final ServicePositions positions = new ServicePositions(portefeuilles, marche);

    @Test
    void criseSurLePortefeuilleActuel() {
        positions.ajouter("WTI", 50_000);
        positions.ajouter("CL", -50);
        // variations synthétiques quotidiennes à partir du 02/01/2015, une par jour calendaire
        ResultatCrise r = crises.evaluer(new CriseHistorique("Test", LocalDate.of(2015, 1, 2), LocalDate.of(2015, 2, 1)));
        assertEquals(31, r.observations());
        assertEquals(1.0, r.efficacite().orElseThrow(), 1e-9);   // WTI identique à CL, 50 contrats = 4 M$
        assertEquals(4, crises.crisesPredefinies().size());
    }

    @Test
    void criseSansPositionPhysique() {
        positions.ajouter("CL", -1);
        assertEquals("AUCUN_PHYSIQUE", assertThrows(ExceptionMetier.class,
                () -> crises.evaluer(CriseHistorique.predefinies().get(0))).getCode());
    }
}
