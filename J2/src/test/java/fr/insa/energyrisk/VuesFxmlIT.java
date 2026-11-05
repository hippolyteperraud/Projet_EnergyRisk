package fr.insa.energyrisk;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import fr.insa.energyrisk.controleur.Ecran;
import fr.insa.energyrisk.controleur.ExecuteurTaches;
import fr.insa.energyrisk.controleur.Navigation;
import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Charge chaque fenêtre FXML avec la fabrique de contrôleurs : détecte une erreur de FXML,
 * un fx:id ou un gestionnaire #onXxx absent du contrôleur. Demande un affichage.
 */
class VuesFxmlIT {

    static FabriqueControleurs fabrique;

    @BeforeAll
    static void demarrerJavaFX() {
        assumeTrue(System.getenv("CI") == null, "pas d'affichage en intégration continue");
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException dejaDemarre) {
            // JavaFX déjà démarré par un autre test
        }
        fabrique = new FabriqueControleurs(() -> new ResumeMiseAJour(true, List.of(), 0.1, null),
                new Navigation(null), new ExecuteurTaches());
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
