package fr.insa.energyrisk;

import fr.insa.energyrisk.controleur.Ecran;
import fr.insa.energyrisk.controleur.ExecuteurTaches;
import fr.insa.energyrisk.controleur.Navigation;
import fr.insa.energyrisk.infra.BaseSQLite;
import fr.insa.energyrisk.modele.service.ServicePositions;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TabPane;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * Aperçus PNG des écrans, sur une base remplie par le pipeline (API simulées) et un portefeuille
 * de démonstration. Lancé seulement sur demande :
 * {@code mvn verify -Dit.test=ApercuEcransIT -Dapercu.dossier=<dossier> [-Dapercu.ecrans=RISQUE,COUVERTURE]}.
 */
class ApercuEcransIT {

    /** Dans target/ : les tâches de fond des écrans peuvent encore lire la base à la fin du test. */
    final Path dossier = Path.of("target", "apercu-ecrans-it");

    /** Remplit l'écran comme le ferait l'utilisateur, puis lance son calcul. */
    @SuppressWarnings("unchecked")
    private static void preparer(Ecran ecran, Scene s) {
        if (ecran == Ecran.CRISES) {
            ((javafx.scene.control.ComboBox<Object>) s.lookup("#choixCrise")).getSelectionModel().select(2);
            s.getRoot().lookupAll(".button").stream().map(n -> (Button) n)
                    .filter(b -> b.getText().startsWith("Rejouer")).findFirst().ifPresent(Button::fire);
        }
        if (ecran == Ecran.ANALYSTE_IA) {
            ((Button) s.lookup("#boutonPoserToutes")).fire();
        }
        if (ecran == Ecran.COMPARAISON_IA) {
            ((TabPane) s.lookup("#onglets")).getSelectionModel().select(0);
        }
    }

    @Test
    void rendre() throws Exception {
        String sortie = System.getProperty("apercu.dossier");
        org.junit.jupiter.api.Assumptions.assumeTrue(sortie != null, "aperçus non demandés (-Dapercu.dossier)");
        java.nio.file.Files.createDirectories(Path.of(sortie));   // ImageIO n'écrit pas dans un dossier absent
        try {
            Platform.startup(() -> { });
            Platform.setImplicitExit(false);
        } catch (IllegalStateException deja) {
            // déjà démarré
        }
        java.nio.file.Files.createDirectories(dossier);
        java.nio.file.Files.deleteIfExists(dossier.resolve("energyrisk.db"));
        BaseSQLite base = BaseSimulee.remplir(dossier);
        Services services = App.creerServices(base, dossier.resolve("energyrisk.db"), new ModelesSimulesVaries());
        ServicePositions positions = services.positions();
        positions.ajouter("WTI", 50_000);
        positions.ajouter("KEROSENE", 1_000_000);
        positions.ajouter("CL", -40);
        services.banc().lancer(avancement -> { });   // échanges enregistrés, pour l'écran du banc d'essai
        // trois modèles simulés, chacun avec ses fautes, et un quatrième sur un échantillon : écran de comparaison
        services.comparaison().lancer(List.of("gpt-6-luna", "gpt-5.4-nano"), 45, 5.0, avancement -> { });
        services.comparaison().lancer(List.of("gpt-4.1-mini"), 9, 5.0, avancement -> { });
        // analyste : un autre modèle a déjà répondu sur ces positions, ses réponses s'affichent sous la démarche
        services.analyste().changerModele("gpt-5.4-nano");
        services.analyste().poserToutes(avancement -> { });
        services.analyste().changerModele("gpt-4o-mini");
        services.analyste().poserToutes(avancement -> { });
        FabriqueControleurs fabrique = new FabriqueControleurs(services, new Navigation(null), new ExecuteurTaches());
        for (String nom : System.getProperty("apercu.ecrans", "PRINCIPALE,RISQUE,COUVERTURE,CRISES,ANALYSTE_IA,BANC_ESSAI,COMPARAISON_IA")
                .split(",")) {
            Ecran ecran = Ecran.valueOf(nom);
            CompletableFuture<Scene> scene = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    FXMLLoader chargeur = new FXMLLoader(Ecran.class.getResource("/fr/insa/energyrisk/vue/" + ecran.fichierFxml()));
                    chargeur.setControllerFactory(fabrique);
                    Scene s = new Scene(chargeur.<Parent>load());
                    s.getStylesheets().add(Ecran.class.getResource("/fr/insa/energyrisk/vue/style.css").toExternalForm());
                    Stage fenetre = new Stage();
                    fenetre.setScene(s);
                    fenetre.setOpacity(0);
                    fenetre.show();
                    preparer(ecran, s);
                    scene.complete(s);
                } catch (Throwable e) {
                    scene.completeExceptionally(e);
                }
            });
            // Premier écran : JavaFX charge sa feuille de style par défaut, plus de 20 s quand un antivirus inspecte chaque fichier
            Scene s = scene.get(120, TimeUnit.SECONDS);
            Thread.sleep(4000);
            CompletableFuture<BufferedImage> image = new CompletableFuture<>();
            Platform.runLater(() -> {
                WritableImage capture = s.snapshot(null);
                int w = (int) capture.getWidth();
                int h = (int) capture.getHeight();
                BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        img.setRGB(x, y, capture.getPixelReader().getArgb(x, y));
                    }
                }
                ((Stage) s.getWindow()).close();
                image.complete(img);
            });
            ImageIO.write(image.get(120, TimeUnit.SECONDS), "png", new File(sortie, nom.toLowerCase() + ".png"));
            if (ecran == Ecran.COMPARAISON_IA) {
                capturerOnglets(fabrique, new File(sortie));
            }
        }
    }

    /** Chaque onglet de la comparaison des IA : comparaison_ia_0.png (Résultats) à comparaison_ia_2.png (Lancer un test). */
    private static void capturerOnglets(FabriqueControleurs fabrique, File sortie) throws Exception {
        for (int onglet = 0; onglet < 3; onglet++) {
            int choisi = onglet;
            CompletableFuture<Scene> scene = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    FXMLLoader chargeur = new FXMLLoader(Ecran.class.getResource("/fr/insa/energyrisk/vue/" + Ecran.COMPARAISON_IA.fichierFxml()));
                    chargeur.setControllerFactory(fabrique);
                    Scene s = new Scene(chargeur.<Parent>load());
                    s.getStylesheets().add(Ecran.class.getResource("/fr/insa/energyrisk/vue/style.css").toExternalForm());
                    Stage fenetre = new Stage();
                    fenetre.setScene(s);
                    fenetre.setOpacity(0);
                    fenetre.show();
                    ((TabPane) s.lookup("#onglets")).getSelectionModel().select(choisi);
                    scene.complete(s);
                } catch (Throwable e) {
                    scene.completeExceptionally(e);
                }
            });
            Scene s = scene.get(120, TimeUnit.SECONDS);
            Thread.sleep(3000);
            // L'écran choisit lui-même son onglet à l'ouverture : on reprend la main une fois les résultats affichés
            Platform.runLater(() -> {
                ((TabPane) s.lookup("#onglets")).getSelectionModel().select(choisi);
                if (choisi == 1) {      // une question choisie : la démarche de chaque IA s'affiche
                    ((javafx.scene.control.TableView<?>) s.lookup("#tableQuestions")).getSelectionModel().select(7);
                }
            });
            Thread.sleep(1500);
            CompletableFuture<BufferedImage> image = new CompletableFuture<>();
            Platform.runLater(() -> {
                WritableImage capture = s.snapshot(null);
                BufferedImage img = new BufferedImage((int) capture.getWidth(), (int) capture.getHeight(), BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < img.getHeight(); y++) {
                    for (int x = 0; x < img.getWidth(); x++) {
                        img.setRGB(x, y, capture.getPixelReader().getArgb(x, y));
                    }
                }
                ((Stage) s.getWindow()).close();
                image.complete(img);
            });
            ImageIO.write(image.get(120, TimeUnit.SECONDS), "png", new File(sortie, "comparaison_ia_" + onglet + ".png"));
        }
    }
}
