package fr.insa.energyrisk.modele.service;

import static fr.insa.energyrisk.doubles.Marche.CL;
import static fr.insa.energyrisk.doubles.Marche.HO;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.doubles.DepotMarcheMemoire;
import fr.insa.energyrisk.doubles.DepotPortefeuilleMemoire;
import fr.insa.energyrisk.doubles.Marche;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;
import fr.insa.energyrisk.modele.domaine.port.ModulePython;
import fr.insa.energyrisk.modele.domaine.portefeuille.SynthesePortefeuille;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Services du jalon J3, sur des doubles en mémoire des ports (tests unitaires). */
class ServicesJ3Test {

    final DepotMarcheMemoire marche = Marche.depot();
    final DepotPortefeuilleMemoire portefeuilles = new DepotPortefeuilleMemoire();
    final ServicePositions positions = new ServicePositions(portefeuilles, marche);

    @Test
    void instrumentsSaisissablesProduitsDetenablesPuisContrats() {
        assertEquals(List.of("WTI", "KEROSENE", "CL", "HO"),
                positions.instruments().stream().map(Instrument::getCode).toList());
    }

    @Test
    void syntheseEgaleAuCalculALaMain() {
        positions.ajouter("WTI", 50_000);          // 4 000 000 $
        positions.ajouter("KEROSENE", 1_000_000);  // 2 500 000 $
        positions.ajouter("CL", -40);              // -3 200 000 $
        positions.ajouter("HO", -20);              // -2 016 000 $

        SynthesePortefeuille s = positions.synthese();

        assertEquals(6_500_000, s.totalPhysique(), 1e-6);
        assertEquals(-5_216_000, s.totalCouverture(), 1e-6);
        assertEquals(1_284_000, s.totalNet(), 1e-6);
    }

    @Test
    void reglesDeSaisieEtDeModification() {
        long id = positions.ajouter("CL", -40).getId();
        assertThrows(ExceptionMetier.class, () -> positions.ajouter("CL", 1.5));
        assertThrows(ExceptionMetier.class, () -> positions.ajouter("DIESEL_NY", 10));
        assertThrows(ExceptionMetier.class, () -> positions.modifier(id, -2.5));
        positions.modifier(id, -30);
        assertEquals(-30, positions.portefeuille().couvertures().get(0).getQuantite());
        positions.supprimer(id);
        assertTrue(positions.portefeuille().positions().isEmpty());
    }

    @Test
    void parametresValidesAvantEnregistrement() {
        ServiceParametres service = new ServiceParametres(portefeuilles);
        Parametres faux = new Parametres(0.9, 1, 500, null, 104, "m", 0.6, 1000);
        assertThrows(ExceptionMetier.class, () -> service.enregistrer(faux));
        assertEquals(Parametres.parDefaut(), service.lire());

        Parametres bons = new Parametres(0.95, 2, 750, Parametres.parDefaut().frequenceCouverture(), 52,
                "m", 0.6, 1000);
        service.enregistrer(bons);
        assertSame(bons, service.lire());
    }

    @Test
    void miseAJourEnEchecDevientUneErreurMetier() {
        ServiceDonnees donnees = new ServiceDonnees(marche, python(
                new ResumeMiseAJour(false, List.of(), 0.1, "Variable d'environnement FRED_API_KEY absente.")));
        ExceptionMetier erreur = assertThrows(ExceptionMetier.class, donnees::mettreAJour);
        assertTrue(erreur.getMessage().contains("FRED_API_KEY"));
    }

    @Test
    void miseAJourReussieRenvoieLeResume() {
        ResumeMiseAJour ok = new ResumeMiseAJour(true, List.of(), 1.0, null);
        assertSame(ok, new ServiceDonnees(marche, python(ok)).mettreAJour());
    }

    static ModulePython python(ResumeMiseAJour resume) {
        return () -> resume;
    }
}
