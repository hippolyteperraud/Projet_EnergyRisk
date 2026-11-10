package fr.insa.energyrisk.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Intégration Java -- Python avec le vrai module (dossier python/ du projet).
 * Le test sur les vraies API ne tourne qu'avec les clés et -Denergyrisk.reseau=true.
 */
class ModulePythonProcessusIT {

    static final String INTERPRETEUR = System.getProperty("energyrisk.python", "python");

    @TempDir
    Path dossier;

    @Test
    void majSansCleRenvoieUneErreurMetier() {
        assumeTrue(pythonDisponible(), "interpréteur Python introuvable");
        assumeTrue(!clesPresentes(), "clés présentes : ce test appellerait les API");
        Path base = dossier.resolve("data").resolve("energyrisk.db");

        ResumeMiseAJour resume = new ModulePythonProcessus(INTERPRETEUR, base).mettreAJour();

        assertFalse(resume.ok());
        assertTrue(resume.erreur().contains("_API_KEY"), resume.erreur());
        assertTrue(Files.exists(base));
    }

    @Test
    void majAvecLesVraiesApi() {
        assumeTrue(pythonDisponible() && clesPresentes() && Boolean.getBoolean("energyrisk.reseau"),
                "réservé à un essai réel : clés FRED et EIA et -Denergyrisk.reseau=true");
        Path base = dossier.resolve("energyrisk.db");

        ResumeMiseAJour resume = new ModulePythonProcessus(INTERPRETEUR, base).mettreAJour();

        assertTrue(resume.ok(), resume::erreur);
        assertEquals(17 + 4, resume.series().size());   // et les 4 prolongements Yahoo
        assertTrue(resume.series().stream().allMatch(s -> s.ajoutees() > 0), "chaque série doit recevoir des prix");
    }

    @Test
    void interpreteurIntrouvableEstUneErreurTechnique() {
        ModulePythonProcessus module = new ModulePythonProcessus("interpreteur-qui-n-existe-pas",
                dossier.resolve("e.db"));
        assertThrows(ExceptionTechnique.class, module::mettreAJour);
    }

    static boolean clesPresentes() {
        return System.getenv("FRED_API_KEY") != null && System.getenv("EIA_API_KEY") != null;
    }

    static boolean pythonDisponible() {
        try {
            return new ProcessBuilder(INTERPRETEUR, "--version").start().waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
