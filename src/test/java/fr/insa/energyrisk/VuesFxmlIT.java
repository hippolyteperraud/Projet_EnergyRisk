package fr.insa.energyrisk;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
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
        Services services = App.creerServices(base, DOSSIER.resolve("energyrisk.db"), new ModeleSimule());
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

    /** Sans position, l'écran Risque le dit dans sa fenêtre : une alerte, en rendant le focus, se rouvrirait sans fin. */
    @Test
    void risqueSansPositionMessageDansLaFenetreSansAlerte() throws Exception {
        CompletableFuture<FXMLLoader> charge = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader chargeur = new FXMLLoader(Ecran.class.getResource("/fr/insa/energyrisk/vue/" + Ecran.RISQUE.fichierFxml()));
                chargeur.setControllerFactory(fabrique);
                chargeur.load();
                charge.complete(chargeur);
            } catch (Throwable e) {
                charge.completeExceptionally(e);
            }
        });
        Label periode = (Label) charge.get(20, TimeUnit.SECONDS).getNamespace().get("libellePeriode");
        for (int essai = 0; essai < 100 && !periode.getText().contains("Aucune position"); essai++) {
            Thread.sleep(100);
        }
        assertTrue(periode.getText().contains("Aucune position"), periode.getText());
        CompletableFuture<Boolean> alerte = new CompletableFuture<>();
        Platform.runLater(() -> alerte.complete(Window.getWindows().stream()
                .anyMatch(w -> w.getScene() != null && w.getScene().getRoot() instanceof DialogPane)));
        assertFalse(alerte.get(20, TimeUnit.SECONDS));
    }
}
