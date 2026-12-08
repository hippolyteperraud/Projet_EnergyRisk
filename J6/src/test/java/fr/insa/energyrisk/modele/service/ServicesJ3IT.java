package fr.insa.energyrisk.modele.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.BaseDeTest;
import fr.insa.energyrisk.infra.BaseSQLite;
import fr.insa.energyrisk.infra.DepotMarcheSQLite;
import fr.insa.energyrisk.infra.DepotPortefeuilleSQLite;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;
import fr.insa.energyrisk.modele.domaine.port.ModulePython;
import fr.insa.energyrisk.modele.domaine.portefeuille.SynthesePortefeuille;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Services du jalon J3 sur une vraie base SQLite de test ; le module Python est remplacé par un double. */
class ServicesJ3IT {

    @TempDir
    Path dossier;

    BaseSQLite base;
    ServicePositions positions;

    @BeforeEach
    void preparer() {
        base = BaseDeTest.remplie(dossier);
        positions = new ServicePositions(new DepotPortefeuilleSQLite(base), new DepotMarcheSQLite(base));
    }

    @Test
    void instrumentsSaisissables() {
        assertEquals(List.of("WTI", "KEROSENE", "CL", "HO"),
                positions.instruments().stream().map(Instrument::getCode).toList());
    }

    @Test
    void syntheseEgaleAuCalculALaMain() {
        positions.ajouter("WTI", 50_000);          // 50 000 x 80 = 4 000 000 $
        positions.ajouter("KEROSENE", 1_000_000);  // 1 000 000 x 2,5 = 2 500 000 $
        positions.ajouter("CL", -40);              // -40 x 1 000 x 80 = -3 200 000 $
        positions.ajouter("HO", -20);              // -20 x 42 000 x 2,4 = -2 016 000 $

        SynthesePortefeuille s = positions.synthese();

        assertEquals(4, s.lignes().size());
        assertEquals(6_500_000, s.totalPhysique(), 1e-6);
        assertEquals(-5_216_000, s.totalCouverture(), 1e-6);
        assertEquals(1_284_000, s.totalNet(), 1e-6);
        assertEquals(80.0, s.lignes().get(0).prix());
    }

    @Test
    void syntheseSansPrixNeBloquePas() {
        BaseDeTest.executer(base, "DELETE FROM prix WHERE code = 'KEROSENE'");
        positions.ajouter("KEROSENE", 1000);
        SynthesePortefeuille s = positions.synthese();
        assertTrue(Double.isNaN(s.lignes().get(0).exposition()));
        assertTrue(Double.isNaN(s.totalPhysique()));
    }

    @Test
    void modificationSoumiseAuxMemesRegles() {
        long id = positions.ajouter("CL", -40).getId();
        assertThrows(ExceptionMetier.class, () -> positions.modifier(id, -2.5));
        positions.modifier(id, -30);
        assertEquals(-30, positions.portefeuille().couvertures().get(0).getQuantite());
        assertThrows(ExceptionMetier.class, () -> positions.modifier(999, 1));
        assertThrows(ExceptionMetier.class, () -> positions.ajouter("INCONNU", 1));
    }

    @Test
    void parametresValidesAvantEnregistrement() {
        ServiceParametres service = new ServiceParametres(new DepotPortefeuilleSQLite(base));
        Parametres faux = new Parametres(0.9, 1, 500, null, 104, "m", 0.6, 1000);
        ExceptionMetier erreur = assertThrows(ExceptionMetier.class, () -> service.enregistrer(faux));
        assertTrue(erreur.getMessage().contains("confiance"));
        assertEquals(Parametres.parDefaut(), service.lire());
    }

    @Test
    void miseAJourEnEchecDevientUneErreurMetier() {
        ModulePython enPanne = () -> new ResumeMiseAJour(false, List.of(), 0.1, "Variable d'environnement FRED_API_KEY absente.");
        ServiceDonnees donnees = new ServiceDonnees(new DepotMarcheSQLite(base), enPanne);
        ExceptionMetier erreur = assertThrows(ExceptionMetier.class, donnees::mettreAJour);
        assertTrue(erreur.getMessage().contains("FRED_API_KEY"));
    }
}
