package fr.insa.energyrisk.infra;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;
import fr.insa.energyrisk.modele.domaine.marche.ResumeSerie;
import fr.insa.energyrisk.modele.domaine.port.ModulePython;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Lance {@code <interpréteur> -m energyrisk <commande> --base <base>} et lit son résumé JSON
 * (document 3, « Échange Java -- Python »). Un code de sortie non nul, un dépassement du délai
 * ou un résumé illisible sont des erreurs techniques ; {@code "ok": false} est une erreur métier,
 * renvoyée dans le résumé.
 */
public class ModulePythonProcessus implements ModulePython {

    public static final Duration DELAI_MAX = Duration.ofMinutes(5);
    static final int VERSION_PROTOCOLE = 1;
    /** Dossier du paquet Python, relatif au dossier de lancement de l'application. */
    private static final Path DOSSIER_PYTHON = Path.of("python");

    /** Interpréteur déclaré : ce n'est pas un réglage de l'utilisateur (voir le README, « Installation »). */
    public static final String INTERPRETEUR = "python";

    private final String interpreteur;
    private final Path cheminBase;
    private final ObjectMapper json = new ObjectMapper();

    public ModulePythonProcessus(Path cheminBase) {
        this(INTERPRETEUR, cheminBase);
    }

    /** Pour les tests : un interpréteur absent, ou celui de l'environnement de test. */
    ModulePythonProcessus(String interpreteur, Path cheminBase) {
        this.interpreteur = interpreteur;
        this.cheminBase = cheminBase;
    }

    @Override
    public ResumeMiseAJour mettreAJour() {
        return resumeMiseAJour(executer(List.of("maj")));
    }

    private JsonNode executer(List<String> arguments) {
        List<String> commande = new ArrayList<>(List.of(interpreteur, "-m", "energyrisk"));
        commande.addAll(arguments);
        commande.addAll(List.of("--base", cheminBase.toAbsolutePath().toString()));

        Path sortie = null;
        Path erreurs = null;
        try {
            // Sorties dans des fichiers : le processus ne bloque jamais sur un tampon plein.
            sortie = Files.createTempFile("energyrisk-sortie", ".json");
            erreurs = Files.createTempFile("energyrisk-erreurs", ".txt");
            Process processus = new ProcessBuilder(commande)
                    .directory(DOSSIER_PYTHON.toFile())
                    .redirectOutput(sortie.toFile())
                    .redirectError(erreurs.toFile())
                    .start();
            if (!processus.waitFor(DELAI_MAX.toSeconds(), TimeUnit.SECONDS)) {
                processus.destroyForcibly();
                throw new ExceptionTechnique("Le module Python a dépassé " + DELAI_MAX.toMinutes() + " minutes.", null);
            }
            if (processus.exitValue() != 0) {
                throw new ExceptionTechnique("Le module Python a échoué (code " + processus.exitValue() + ") : "
                        + fin(Files.readString(erreurs, StandardCharsets.UTF_8)), null);
            }
            return lireResume(Files.readString(sortie, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new ExceptionTechnique("Lancement du module Python impossible (interpréteur « "
                    + commande.get(0) + " », dossier « " + DOSSIER_PYTHON.toAbsolutePath() + " »).", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExceptionTechnique("Attente du module Python interrompue.", e);
        } finally {
            supprimer(sortie);
            supprimer(erreurs);
        }
    }

    /** Vérifie le protocole : un objet JSON de la version attendue. */
    JsonNode lireResume(String texte) {
        JsonNode resume;
        try {
            resume = json.readTree(texte);
        } catch (IOException e) {
            throw new ExceptionTechnique("Résumé JSON du module Python illisible : " + fin(texte), e);
        }
        if (resume == null || !resume.isObject()) {
            throw new ExceptionTechnique("Le module Python n'a renvoyé aucun résumé JSON.", null);
        }
        if (resume.path("version").asInt() != VERSION_PROTOCOLE) {
            throw new ExceptionTechnique("Version du protocole Python inattendue : " + resume.path("version"), null);
        }
        return resume;
    }

    static ResumeMiseAJour resumeMiseAJour(JsonNode resume) {
        List<ResumeSerie> series = new ArrayList<>();
        for (JsonNode serie : resume.path("series")) {
            series.add(new ResumeSerie(serie.path("code").asText(), serie.path("source").asText(),
                    serie.path("ajoutees").asInt(), serie.path("ecartees").asInt(), date(serie.path("dernier"))));
        }
        return new ResumeMiseAJour(resume.path("ok").asBoolean(), series,
                resume.path("duree_s").asDouble(), erreur(resume));
    }

    /** Message lisible d'une erreur métier, sinon son code ; vide si {@code ok}. */
    private static String erreur(JsonNode resume) {
        if (resume.path("ok").asBoolean()) {
            return null;
        }
        return resume.hasNonNull("message") ? resume.get("message").asText() : resume.path("erreur").asText("ERREUR");
    }

    private static LocalDate date(JsonNode valeur) {
        return valeur.isTextual() ? LocalDate.parse(valeur.asText()) : null;
    }

    /** Fin d'un texte trop long pour un message d'erreur. */
    private static String fin(String texte) {
        String nettoye = texte.strip();
        return nettoye.length() <= 600 ? nettoye : "…" + nettoye.substring(nettoye.length() - 600);
    }

    private static void supprimer(Path fichier) {
        if (fichier != null) {
            try {
                Files.deleteIfExists(fichier);
            } catch (IOException ignoree) {
                // fichier temporaire : le système le nettoiera
            }
        }
    }
}
