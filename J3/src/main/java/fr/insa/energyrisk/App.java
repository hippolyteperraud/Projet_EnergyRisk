package fr.insa.energyrisk;

import fr.insa.energyrisk.controleur.ExecuteurTaches;
import fr.insa.energyrisk.controleur.Navigation;
import fr.insa.energyrisk.infra.BaseSQLite;
import fr.insa.energyrisk.infra.DepotMarcheSQLite;
import fr.insa.energyrisk.infra.DepotPortefeuilleSQLite;
import fr.insa.energyrisk.infra.ModulePythonProcessus;
import fr.insa.energyrisk.modele.service.ServiceDonnees;
import fr.insa.energyrisk.modele.service.ServicePositions;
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
        Services services = creerServices(base, CHEMIN_BASE);

        Navigation navigation = new Navigation(fenetre);
        ExecuteurTaches executeur = new ExecuteurTaches();
        FabriqueControleurs fabrique = new FabriqueControleurs(services, navigation, executeur);
        navigation.definirFabrique(fabrique);
        navigation.afficherPrincipale();
        return fabrique;
    }

    /**
     * Crée les adaptateurs et les services sur une base déjà initialisée ;
     * utilisé aussi par les tests d'intégration, qui vérifient ainsi l'assemblage réel.
     */
    static Services creerServices(BaseSQLite base, Path cheminBase) {
        // 1. Dépôts
        DepotMarcheSQLite marche = new DepotMarcheSQLite(base);
        DepotPortefeuilleSQLite portefeuilles = new DepotPortefeuilleSQLite(base);

        // 2. Adaptateur externe : le module Python
        ModulePythonProcessus python = new ModulePythonProcessus(cheminBase);

        // 3. Services
        return new Services(new ServiceDonnees(marche, python), new ServicePositions(portefeuilles, marche));
    }
}
