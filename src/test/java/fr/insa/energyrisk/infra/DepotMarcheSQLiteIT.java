package fr.insa.energyrisk.infra;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.BaseDeTest;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.marche.CatalogueInstruments;
import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.EtatSerie;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.marche.ProduitPhysique;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DepotMarcheSQLiteIT {

    @TempDir
    Path dossier;

    DepotMarcheSQLite depot;
    CatalogueInstruments catalogue;

    @BeforeEach
    void preparer() {
        depot = new DepotMarcheSQLite(BaseDeTest.remplie(dossier));
        catalogue = depot.catalogue();
    }

    @Test
    void catalogueSansLeContrat2() {
        assertEquals(List.of("WTI", "KEROSENE", "DIESEL_NY"),
                catalogue.produits().stream().map(Instrument::getCode).toList());
        assertEquals(List.of("WTI", "KEROSENE"),
                catalogue.produitsDetenables().stream().map(Instrument::getCode).toList());
        assertEquals(List.of("CL", "HO"), catalogue.contrats().stream().map(Instrument::getCode).toList());
        ContratATerme ho = (ContratATerme) catalogue.trouver("HO");
        assertEquals(42000, ho.multiplicateur());
        assertEquals("DIESEL_NY", ho.getValorisation().getCode());
        assertEquals(ho, catalogue.contratDeFamille((ProduitPhysique) catalogue.trouver("KEROSENE")));
    }

    @Test
    void prixCourantsDernierPrixPositifEtContratsAuSpot() {
        PrixCourants prix = depot.prixCourants();
        assertEquals(80.0, prix.prix(catalogue.trouver("WTI")));
        assertEquals(80.0, prix.prix(catalogue.trouver("CL")));          // spot WTI, pas le prix du contrat
        assertEquals(2.4, prix.prix(catalogue.trouver("HO")));           // le prix négatif est ignoré
        assertEquals(LocalDate.of(2026, 10, 16), prix.date(catalogue.trouver("HO")));
    }

    @Test
    void variationsSurLaFenetreCommune() {
        List<Instrument> instruments = List.of(catalogue.trouver("WTI"), catalogue.trouver("HO"));
        MatriceVariations m = depot.variations(instruments, Frequence.QUOTIDIENNE, 10);

        assertEquals(List.of(LocalDate.of(2024, 1, 2), LocalDate.of(2024, 1, 4)), m.dates());
        assertArrayEquals(new double[] {0.01, 0.03}, m.colonne(catalogue.trouver("WTI")));
        assertArrayEquals(new double[] {0.005, 0.02}, m.colonne(catalogue.trouver("HO")));
    }

    @Test
    void variationsLesNDernieresEtParPeriode() {
        List<Instrument> wtiCl = List.of(catalogue.trouver("WTI"), catalogue.trouver("CL"));
        MatriceVariations dernieres = depot.variations(wtiCl, Frequence.QUOTIDIENNE, 2);
        assertEquals(List.of(LocalDate.of(2024, 1, 3), LocalDate.of(2024, 1, 4)), dernieres.dates());

        MatriceVariations periode = depot.variations(wtiCl, Frequence.QUOTIDIENNE,
                LocalDate.of(2024, 1, 2), LocalDate.of(2024, 1, 3));
        assertEquals(2, periode.nombreObservations());

        assertEquals(1, depot.variations(List.of(catalogue.trouver("WTI")), Frequence.HEBDOMADAIRE, 10)
                .nombreObservations());
    }

    @Test
    void etatDesSeriesEtJournal() {
        List<EtatSerie> etats = depot.etatSeries();
        EtatSerie wti = etats.stream().filter(e -> e.code().equals("WTI")).findFirst().orElseThrow();
        assertEquals(LocalDate.of(2026, 10, 20), wti.dernierPrix());
        assertEquals(2, wti.nombrePrix());
        assertEquals(7, etats.size());
    }

    @Test
    void lesProlongementsYahooApparaissentApresLesSeriesSansToucherAuxPrix() throws Exception {
        BaseSQLite base = BaseDeTest.remplie(dossier.resolve("yahoo"));
        DepotMarcheSQLite avecYahoo = new DepotMarcheSQLite(base);
        int series = avecYahoo.etatSeries().size();
        try (Connection connexion = base.connexion(); Statement requete = connexion.createStatement()) {
            requete.executeUpdate("INSERT INTO prix_yahoo VALUES ('CL', '2026-10-21', 81.0), ('CL', '2026-10-22', 82.0)");
        }

        List<EtatSerie> etats = avecYahoo.etatSeries();

        assertEquals(series + 1, etats.size());
        EtatSerie yahoo = etats.get(etats.size() - 1);
        assertEquals("CL (Yahoo)", yahoo.code());
        assertEquals("Yahoo", yahoo.source());
        assertEquals(LocalDate.of(2026, 10, 22), yahoo.dernierPrix());
        assertEquals(2, yahoo.nombrePrix());
        assertEquals(80.0, avecYahoo.prixCourants().prix(avecYahoo.catalogue().trouver("CL")));   // toujours le spot de WTI
    }

    @Test
    void baseVideSansErreur() {
        DepotMarcheSQLite vide = new DepotMarcheSQLite(BaseDeTest.vide(dossier.resolve("vide")));
        assertTrue(vide.catalogue().estVide());
        assertFalse(vide.prixCourants().contient(catalogue.trouver("WTI")));
        assertNull(vide.variations(List.of(), Frequence.QUOTIDIENNE, 5).debut());
    }
}
