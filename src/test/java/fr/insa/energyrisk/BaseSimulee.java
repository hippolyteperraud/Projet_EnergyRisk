package fr.insa.energyrisk;

import fr.insa.energyrisk.infra.BaseSQLite;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Base remplie par le vrai pipeline Python sur les API simulées (python/tests/remplir_base.py) :
 * 17 séries de 2020 à fin 2021, avec échéances, prix négatif et valeur manquante.
 */
public final class BaseSimulee {

    public static final String INTERPRETEUR = System.getProperty("energyrisk.python", "python");

    private BaseSimulee() {
    }

    public static boolean pythonDisponible() {
        try {
            return new ProcessBuilder(INTERPRETEUR, "--version").start().waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    public static BaseSQLite remplir(Path dossier) throws Exception {
        Path chemin = dossier.resolve("energyrisk.db").toAbsolutePath();
        Process processus = new ProcessBuilder(INTERPRETEUR, "-m", "tests.remplir_base", chemin.toString())
                .directory(new File("python"))
                .redirectErrorStream(true)
                .start();
        String sortie = new String(processus.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!processus.waitFor(120, TimeUnit.SECONDS) || processus.exitValue() != 0) {
            throw new IllegalStateException("remplissage de la base impossible : " + sortie);
        }
        BaseSQLite base = new BaseSQLite(chemin);
        base.initialiserSchema();
        return base;
    }
}
