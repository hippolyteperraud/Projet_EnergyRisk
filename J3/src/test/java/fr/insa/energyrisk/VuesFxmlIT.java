package fr.insa.energyrisk;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import fr.insa.energyrisk.controleur.Ecran;
import fr.insa.energyrisk.controleur.ExecuteurTaches;
import fr.insa.energyrisk.controleur.Navigation;
import fr.insa.energyrisk.infra.BaseSQLite;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Charge chaque fenêtre FXML avec la fabrique de contrôleurs, sur une base remplie par le pipeline
 * (API simulées) : détecte une erreur de FXML, un fx:id ou un gestionnaire #onXxx absent du contrôleur,
 * une erreur d'initialize(). Demande un affichage : ignoré en intégration continue (variable CI).
 * La base est dans target/ : des tâches de fond des écrans peuvent encore la lire à la fin du test.
 */
class VuesFxmlIT {

    static final Path DOSSIER = Path.of("target", "vues-fxml-it");

    static FabriqueControleurs fabrique;

    @BeforeAll
    static void demarrerJavaFX() throws Exception {
        assumeTrue(System.getenv("CI") == null, "pas d'affichage en intégration continue");
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException dejaDemarre) {
            // JavaFX déjà démarré par un autre test
        }
        assumeTrue(BaseSimulee.pythonDisponible(), "interpréteur Python introuvable");
        Files.createDirectories(DOSSIER);
        Files.deleteIfExists(DOSSIER.resolve("energyrisk.db"));
        BaseSQLite base = BaseSimulee.remplir(DOSSIER);
        Services services = App.creerServices(base, DOSSIER.resolve("energyrisk.db"));
        fabrique = new FabriqueControleurs(services, new Navigation(null), new ExecuteurTaches());
    }

    @ParameterizedTest
    @EnumSource(Ecran.class)
    void laFenetreSeCharge(Ecran ecran) throws Exception {
        CompletableFuture<Object> racine = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader chargeur = new FXMLLoader(Ecran.class.getResource("/fr/insa/energyrisk/vue/" + ecran.fichierFxml()));
                chargeur.setControllerFactory(fabrique);
                racine.complete(chargeur.load());
            } catch (Throwable e) {
                racine.completeExceptionally(e);
            }
        });
        assertNotNull(racine.get(20, TimeUnit.SECONDS));
    }
}
