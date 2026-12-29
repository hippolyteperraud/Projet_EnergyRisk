package fr.insa.energyrisk;

import fr.insa.energyrisk.controleur.ExecuteurTaches;
import fr.insa.energyrisk.controleur.Navigation;
import fr.insa.energyrisk.infra.BaseSQLite;
import fr.insa.energyrisk.infra.DepotIASQLite;
import fr.insa.energyrisk.infra.DepotMarcheSQLite;
import fr.insa.energyrisk.infra.DepotPortefeuilleSQLite;
import fr.insa.energyrisk.infra.ModeleOpenAI;
import fr.insa.energyrisk.infra.ModulePythonProcessus;
import fr.insa.energyrisk.modele.domaine.couverture.CouvertureNaive;
import fr.insa.energyrisk.modele.domaine.couverture.EvaluateurCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.MeilleurContrat;
import fr.insa.energyrisk.modele.domaine.couverture.SansCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.StrategieCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.VarianceMinimale;
import fr.insa.energyrisk.modele.domaine.ia.CalculScores;
import fr.insa.energyrisk.modele.domaine.ia.ComparaisonModeles;
import fr.insa.energyrisk.modele.domaine.ia.Verificateur;
import fr.insa.energyrisk.modele.domaine.port.ModeleLangage;
import fr.insa.energyrisk.modele.domaine.risque.MethodeHistorique;
import fr.insa.energyrisk.modele.domaine.risque.MethodeParametrique;
import fr.insa.energyrisk.modele.domaine.risque.MethodeRisque;
import fr.insa.energyrisk.modele.service.ServiceAnalysteIA;
import fr.insa.energyrisk.modele.service.ServiceBancEssai;
import fr.insa.energyrisk.modele.service.ServiceComparaisonModeles;
import fr.insa.energyrisk.modele.service.ServiceCouverture;
import fr.insa.energyrisk.modele.service.ServiceCrises;
import fr.insa.energyrisk.modele.service.ServiceDonnees;
import fr.insa.energyrisk.modele.service.ServiceParametres;
import fr.insa.energyrisk.modele.service.ServicePositions;
import fr.insa.energyrisk.modele.service.ServiceRisque;
import java.net.URL;
import java.nio.file.Path;
import java.util.List;
import javafx.application.Application;
import javafx.scene.image.Image;
import javafx.stage.Stage;

/** Point d'entrée : assemble l'application (injection par constructeur, sans framework). */
public class App extends Application {

    private static final Path CHEMIN_BASE = Path.of("data", "energyrisk.db");

    public static void main(String[] args) {
        // Sous Windows, faire confiance aux mêmes autorités que le système (antivirus qui inspecte HTTPS)
        if (System.getProperty("os.name", "").startsWith("Windows")
                && System.getProperty("javax.net.ssl.trustStoreType") == null) {
            System.setProperty("javax.net.ssl.trustStoreType", "Windows-ROOT");
        }
        launch(args);
    }

    @Override
    public void start(Stage fenetre) {
        ajouterIcone(fenetre);
        assembler(fenetre);
    }

    /** Logo EnergyRisk dans la barre de titre et la barre des tâches ; JavaFX prend la taille la plus nette. */
    private static void ajouterIcone(Stage fenetre) {
        for (int taille : new int[] {16, 24, 32, 48, 64, 128, 256}) {
            URL image = App.class.getResource("icone/icone-" + taille + ".png");
            if (image != null) {
                fenetre.getIcons().add(new Image(image.toExternalForm()));
            }
        }
    }

    /** Ordre d'assemblage : base, services, navigation, puis écran principal. */
    private FabriqueControleurs assembler(Stage fenetre) {
        BaseSQLite base = new BaseSQLite(CHEMIN_BASE);
        base.initialiserSchema();
        Services services = creerServices(base, CHEMIN_BASE, ModeleOpenAI.parDefaut());

        Navigation navigation = new Navigation(fenetre);
        ExecuteurTaches executeur = new ExecuteurTaches();
        FabriqueControleurs fabrique = new FabriqueControleurs(services, navigation, executeur);
        navigation.definirFabrique(fabrique);
        navigation.afficherPrincipale();
        return fabrique;
    }

    /**
     * Crée les adaptateurs, les objets de calcul et les services sur une base déjà initialisée ;
     * utilisé aussi par les tests d'intégration (avec un modèle de langage simulé), qui vérifient
     * ainsi l'assemblage réel.
     */
    static Services creerServices(BaseSQLite base, Path cheminBase, ModeleLangage modele) {
        // 1. Dépôts
        DepotMarcheSQLite marche = new DepotMarcheSQLite(base);
        DepotPortefeuilleSQLite portefeuilles = new DepotPortefeuilleSQLite(base);
        DepotIASQLite depotIA = new DepotIASQLite(base);

        // 2. Adaptateurs externes : le modèle de langage (ModeleOpenAI, clé OPENAI_API_KEY) est fourni par l'appelant
        ServiceParametres parametres = new ServiceParametres(portefeuilles);
        ModulePythonProcessus python = new ModulePythonProcessus(cheminBase);

        // 3. Objets de calcul, puis services
        MethodeRisque historique = new MethodeHistorique();
        List<MethodeRisque> methodes = List.of(historique, new MethodeParametrique());
        List<StrategieCouverture> strategies = List.of(new SansCouverture(),
                new CouvertureNaive(marche::catalogue), new MeilleurContrat(), new VarianceMinimale());
        ServiceRisque risque = new ServiceRisque(marche, portefeuilles, parametres, methodes);
        ServiceAnalysteIA analyste = new ServiceAnalysteIA(marche, portefeuilles, depotIA, modele, new Verificateur(), parametres);
        return new Services(new ServiceDonnees(marche, python),
                new ServicePositions(portefeuilles, marche), parametres, risque,
                new ServiceCouverture(marche, portefeuilles, parametres, strategies, new EvaluateurCouverture(), historique),
                new ServiceCrises(marche, portefeuilles), analyste,
                new ServiceBancEssai(depotIA, analyste, new CalculScores(), parametres),
                new ServiceComparaisonModeles(depotIA, analyste, new ComparaisonModeles(new CalculScores()), parametres));
    }
}
