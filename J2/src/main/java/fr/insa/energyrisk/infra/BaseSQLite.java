package fr.insa.energyrisk.infra;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** Base SQLite partagée avec le module Python ; le schéma vient de {@code sql/schema.sql}. */
public class BaseSQLite {

    private final Path chemin;

    public BaseSQLite(Path chemin) {
        this.chemin = chemin;
    }

    /** Nouvelle connexion, clés étrangères actives ; à fermer par l'appelant. */
    public Connection connexion() {
        try {
            Connection connexion = DriverManager.getConnection("jdbc:sqlite:" + chemin);
            try (Statement requete = connexion.createStatement()) {
                requete.execute("PRAGMA foreign_keys = ON");
                requete.execute("PRAGMA busy_timeout = 30000");
            }
            return connexion;
        } catch (SQLException e) {
            throw new ExceptionTechnique("Ouverture de la base impossible : " + chemin, e);
        }
    }

    /** Crée la base si besoin, passe en mode WAL et applique le schéma (sans effet s'il existe déjà). */
    public void initialiserSchema() {
        try {
            if (chemin.getParent() != null) {
                Files.createDirectories(chemin.getParent());
            }
        } catch (IOException e) {
            throw new ExceptionTechnique("Création du dossier de la base impossible : " + chemin.getParent(), e);
        }
        try (Connection connexion = connexion(); Statement requete = connexion.createStatement()) {
            requete.execute("PRAGMA journal_mode = WAL");
            connexion.setAutoCommit(false);
            for (String instruction : instructionsDuSchema()) {
                requete.execute(instruction);
            }
            connexion.commit();
        } catch (SQLException e) {
            throw new ExceptionTechnique("Application du schéma impossible : " + chemin, e);
        }
    }

    /** Instructions de schema.sql, sans les lignes de commentaire. */
    private static List<String> instructionsDuSchema() {
        try (InputStream flux = BaseSQLite.class.getResourceAsStream("schema.sql")) {
            if (flux == null) {
                throw new ExceptionTechnique("schema.sql absent du classpath", null);
            }
            String texte = new String(flux.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(ligne -> !ligne.strip().startsWith("--"))
                    .collect(Collectors.joining("\n"));
            return Arrays.stream(texte.split(";")).map(String::strip).filter(s -> !s.isEmpty()).toList();
        } catch (IOException e) {
            throw new ExceptionTechnique("Lecture de schema.sql impossible", e);
        }
    }
}
