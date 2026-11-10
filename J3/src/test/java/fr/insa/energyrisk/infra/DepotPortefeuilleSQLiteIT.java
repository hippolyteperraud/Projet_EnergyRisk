package fr.insa.energyrisk.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.BaseDeTest;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.marche.CatalogueInstruments;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DepotPortefeuilleSQLiteIT {

    @TempDir
    Path dossier;

    fr.insa.energyrisk.infra.BaseSQLite base;
    DepotPortefeuilleSQLite depot;
    CatalogueInstruments catalogue;

    @BeforeEach
    void preparer() {
        base = BaseDeTest.remplie(dossier);
        depot = new DepotPortefeuilleSQLite(base);
        catalogue = new DepotMarcheSQLite(base).catalogue();
    }

    @Test
    void positionsConserveesApresRedemarrage() {
        Position stock = depot.ajouter(catalogue.trouver("WTI"), 50_000);
        depot.ajouter(catalogue.trouver("CL"), -40);
        assertTrue(stock.getId() > 0);

        // « redémarrage » : un nouveau dépôt sur la même base
        Portefeuille relu = new DepotPortefeuilleSQLite(new BaseSQLite(dossier.resolve("energyrisk.db"))).charger();

        assertEquals(2, relu.positions().size());
        assertEquals(50_000, relu.physiques().get(0).getQuantite());
        assertEquals(-40, relu.couvertures().get(0).getQuantite());
        assertEquals(stock.getId(), relu.physiques().get(0).getId());
    }

    @Test
    void modifierEtSupprimer() {
        Position stock = depot.ajouter(catalogue.trouver("WTI"), 50_000);
        depot.modifier(stock.getId(), 20_000);
        assertEquals(20_000, depot.charger().positions().get(0).getQuantite());

        depot.supprimer(stock.getId());
        assertTrue(depot.charger().positions().isEmpty());
        assertThrows(ExceptionMetier.class, () -> depot.supprimer(stock.getId()));
    }

    @Test
    void ajoutInvalideRefuseSansEcriture() {
        assertThrows(ExceptionMetier.class, () -> depot.ajouter(catalogue.trouver("CL"), 2.5));
        assertThrows(ExceptionMetier.class, () -> depot.ajouter(catalogue.trouver("DIESEL_NY"), 100));
        assertTrue(depot.charger().positions().isEmpty());
    }
}
