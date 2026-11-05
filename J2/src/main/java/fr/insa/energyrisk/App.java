package fr.insa.energyrisk;

import fr.insa.energyrisk.controleur.ExecuteurTaches;
import fr.insa.energyrisk.controleur.Navigation;
import fr.insa.energyrisk.infra.BaseSQLite;
import fr.insa.energyrisk.infra.ModulePythonProcessus;
import java.nio.file.Path;
import javafx.application.Application;
import javafx.stage.Stage;

/** Point d'entrée : assemble l'application (injection par constructeur, sans framework). */
public class App extends Application {

    private static final Path CHEMIN_BASE = Path.of("data", "energyrisk.db");

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage fenetre) {
        assembler(fenetre);
    }

    /** Ordre d'assemblage du diagramme 11. */
    private FabriqueControleurs assembler(Stage fenetre) {
        BaseSQLite base = new BaseSQLite(CHEMIN_BASE);
        base.initialiserSchema();
        ModulePythonProcessus python = new ModulePythonProcessus(CHEMIN_BASE);

        Navigation navigation = new Navigation(fenetre);
        ExecuteurTaches executeur = new ExecuteurTaches();
        FabriqueControleurs fabrique = new FabriqueControleurs(python, navigation, executeur);
        navigation.definirFabrique(fabrique);
        navigation.afficherPrincipale();
        return fabrique;
    }
}
