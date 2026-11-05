package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;
import fr.insa.energyrisk.modele.domaine.port.ModulePython;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;

/** Écran principal : accès à la maquette de chaque écran et premier appel du module Python. */
public class ControleurPrincipal {

    private final ModulePython python;
    private final Navigation navigation;
    private final ExecuteurTaches executeur;

    @FXML
    private Label libelleSources;
    @FXML
    private Button boutonMiseAJour;
    @FXML
    private ProgressIndicator indicateurActivite;

    public ControleurPrincipal(ModulePython python, Navigation navigation, ExecuteurTaches executeur) {
        this.python = python;
        this.navigation = navigation;
        this.executeur = executeur;
    }

    @FXML
    private void initialize() {
        boutonMiseAJour.disableProperty().bind(indicateurActivite.visibleProperty());
        libelleSources.setText("Module Python : pas encore appelé.");
    }

    /** Premier appel Java vers Python : le module applique le schéma à la base et renvoie son résumé JSON. */
    @FXML
    private void onMettreAJour() {
        executeur.executer(python::mettreAJour, this::afficher, indicateurActivite);
    }

    private void afficher(ResumeMiseAJour resume) {
        libelleSources.setText(resume.ok()
                ? "Module Python : réponse reçue en " + resume.dureeSecondes() + " s."
                : "Module Python : " + resume.erreur());
    }

    @FXML
    private void onAjouterPosition() {
        navigation.ouvrir(Ecran.POSITION);
    }

    /** « Paramètres », directement dans la barre de menus : un menu sans élément ne s'ouvre pas, son libellé réagit au clic. */
    @FXML
    private void onOuvrirParametres() {
        navigation.ouvrir(Ecran.PARAMETRES);
    }

    /** Menus : chaque élément porte le nom de son écran dans {@code userData}. */
    @FXML
    private void onOuvrir(ActionEvent evenement) {
        MenuItem choix = (MenuItem) evenement.getSource();
        navigation.ouvrir(Ecran.valueOf((String) choix.getUserData()));
    }
}
