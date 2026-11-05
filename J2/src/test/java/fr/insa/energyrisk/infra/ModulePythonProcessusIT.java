package fr.insa.energyrisk.infra;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Intégration Java -- Python avec le vrai module (dossier python/ du projet). */
class ModulePythonProcessusIT {

    static final String INTERPRETEUR = System.getProperty("energyrisk.python", "python");

    @TempDir
    Path dossier;

    @Test
    void majCreeLaBase() {
        assumeTrue(pythonDisponible(), "interpréteur Python introuvable");
        Path base = dossier.resolve("data").resolve("energyrisk.db");

        ResumeMiseAJour resume = new ModulePythonProcessus(INTERPRETEUR, base).mettreAJour();

        assertTrue(resume.ok(), resume::erreur);
        assertTrue(resume.series().isEmpty());
        assertTrue(Files.exists(base));
    }

    @Test
    void interpreteurIntrouvableEstUneErreurTechnique() {
        ModulePythonProcessus module = new ModulePythonProcessus("interpreteur-qui-n-existe-pas",
                dossier.resolve("e.db"));
        assertThrows(ExceptionTechnique.class, module::mettreAJour);
    }

    static boolean pythonDisponible() {
        try {
            return new ProcessBuilder(INTERPRETEUR, "--version").start().waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
