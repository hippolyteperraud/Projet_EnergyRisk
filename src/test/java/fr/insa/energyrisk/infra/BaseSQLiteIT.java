package fr.insa.energyrisk.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BaseSQLiteIT {

    static final Set<String> TABLES = Set.of("serie", "prix", "variation", "journal",
            "position", "parametre", "echange_ia", "verification");

    @TempDir
    Path dossier;

    @Test
    void creeLaBaseEtSesHuitTables() throws SQLException {
        BaseSQLite base = new BaseSQLite(dossier.resolve("data").resolve("energyrisk.db"));
        base.initialiserSchema();

        assertTrue(Files.exists(dossier.resolve("data").resolve("energyrisk.db")));
        assertTrue(tables(base).containsAll(TABLES));
    }

    @Test
    void schemaReapplicableSansPerte() throws SQLException {
        BaseSQLite base = new BaseSQLite(dossier.resolve("energyrisk.db"));
        base.initialiserSchema();
        try (Connection c = base.connexion(); Statement s = c.createStatement()) {
            s.executeUpdate("INSERT INTO parametre (cle, valeur) VALUES ('confiance', '0.99')");
        }
        base.initialiserSchema();
        try (Connection c = base.connexion(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT valeur FROM parametre WHERE cle = 'confiance'")) {
            assertTrue(r.next());
            assertEquals("0.99", r.getString(1));
        }
    }

    @Test
    void modeWalEtClesEtrangeresActives() throws SQLException {
        BaseSQLite base = new BaseSQLite(dossier.resolve("energyrisk.db"));
        base.initialiserSchema();
        try (Connection c = base.connexion(); Statement s = c.createStatement()) {
            try (ResultSet r = s.executeQuery("PRAGMA journal_mode")) {
                assertEquals("wal", r.getString(1));
            }
            assertThrows(SQLException.class, () -> s.executeUpdate(
                    "INSERT INTO prix (code, date, valeur) VALUES ('INCONNU', '2024-01-02', 1.0)"));
        }
    }

    private static Set<String> tables(BaseSQLite base) throws SQLException {
        Set<String> noms = new HashSet<>();
        try (Connection c = base.connexion(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table'")) {
            while (r.next()) {
                noms.add(r.getString(1));
            }
        }
        return noms;
    }
}
