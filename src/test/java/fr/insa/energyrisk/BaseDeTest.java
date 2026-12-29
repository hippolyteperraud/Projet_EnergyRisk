package fr.insa.energyrisk;

import fr.insa.energyrisk.infra.BaseSQLite;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Base SQLite de test, remplie comme le ferait le pipeline Python : catalogue réduit
 * (WTI, KEROSENE, DIESEL_NY, CL, CL2, HO, HO2), prix et variations.
 */
public final class BaseDeTest {

    private BaseDeTest() {
    }

    public static BaseSQLite vide(Path dossier) {
        BaseSQLite base = new BaseSQLite(dossier.resolve("energyrisk.db"));
        base.initialiserSchema();
        return base;
    }

    public static BaseSQLite remplie(Path dossier) {
        BaseSQLite base = vide(dossier);
        executer(base,
                "INSERT INTO serie VALUES ('WTI', 'Pétrole WTI', 'FRED', 'DCOILWTICO', 'baril', 'produit', NULL, NULL, 'CL')",
                "INSERT INTO serie VALUES ('KEROSENE', 'Kérosène', 'FRED', 'DJFUELUSGULF', 'gallon', 'produit', NULL, NULL, 'HO')",
                "INSERT INTO serie VALUES ('DIESEL_NY', 'Diesel NY', 'FRED', 'DDFUELNYH', 'gallon', 'valorisation', NULL, NULL, NULL)",
                "INSERT INTO serie VALUES ('CL', 'Contrat WTI', 'EIA', 'RCLC1', 'baril', 'contrat', 1000, 'WTI', 'CL')",
                "INSERT INTO serie VALUES ('CL2', 'Contrat WTI 2', 'EIA', 'RCLC2', 'baril', 'contrat', NULL, NULL, 'CL')",
                "INSERT INTO serie VALUES ('HO', 'Contrat fioul', 'EIA', 'EER_EPD2F_PE1_Y35NY_DPG', 'gallon', 'contrat', 42000, 'DIESEL_NY', 'HO')",
                "INSERT INTO serie VALUES ('HO2', 'Contrat fioul 2', 'EIA', 'EER_EPD2F_PE2_Y35NY_DPG', 'gallon', 'contrat', NULL, NULL, 'HO')",
                // prix : le dernier prix positif est le prix courant
                "INSERT INTO prix VALUES ('WTI', '2026-10-19', 79.0), ('WTI', '2026-10-20', 80.0)",
                "INSERT INTO prix VALUES ('KEROSENE', '2026-10-20', 2.5)",
                "INSERT INTO prix VALUES ('DIESEL_NY', '2026-10-16', 2.4), ('DIESEL_NY', '2026-10-20', -1.0)",
                "INSERT INTO prix VALUES ('CL', '2024-04-05', 86.91), ('CL2', '2024-04-05', 86.5)",
                // variations quotidiennes : HO manque le 2024-01-03 (fenêtre commune)
                "INSERT INTO variation VALUES ('WTI', '2024-01-02', 'QUOTIDIENNE', 0.01, 0), "
                        + "('WTI', '2024-01-03', 'QUOTIDIENNE', -0.02, 0), ('WTI', '2024-01-04', 'QUOTIDIENNE', 0.03, 0), "
                        + "('CL', '2024-01-02', 'QUOTIDIENNE', 0.011, 0), ('CL', '2024-01-03', 'QUOTIDIENNE', -0.019, 0), "
                        + "('CL', '2024-01-04', 'QUOTIDIENNE', 0.028, 1), "
                        + "('HO', '2024-01-02', 'QUOTIDIENNE', 0.005, 0), ('HO', '2024-01-04', 'QUOTIDIENNE', 0.02, 0), "
                        + "('WTI', '2024-01-05', 'HEBDOMADAIRE', 0.04, 0)",
                "INSERT INTO journal (debut, fin, source, code, ajoutees, ecartees, statut, message) VALUES "
                        + "('2026-10-20T09:00:00', '2026-10-20T09:00:05', 'FRED', 'WTI', 2, 1, 'OK', '1 valeur(s) manquante(s)'), "
                        + "('2026-10-21T09:00:00', '2026-10-21T09:00:04', 'FRED', 'WTI', 0, 0, 'OK', 'Aucune nouvelle donnée.')");
        return base;
    }

    public static void executer(BaseSQLite base, String... instructions) {
        try (Connection connexion = base.connexion(); Statement requete = connexion.createStatement()) {
            for (String instruction : instructions) {
                requete.executeUpdate(instruction);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
