package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.io.IOException;
import java.net.URL;
import java.util.EnumMap;
import java.util.Map;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.util.Callback;

/** Ouvre les écrans ; chaque contrôleur est créé par la fabrique, qui lui injecte ses dépendances. */
public class Navigation {

    private static final String DOSSIER_VUES = "/fr/insa/energyrisk/vue/";

    private final Stage fenetrePrincipale;
    private final Map<Ecran, Stage> ouvertes = new EnumMap<>(Ecran.class);
    private Callback<Class<?>, Object> fabrique;

    public Navigation(Stage fenetrePrincipale) {
        this.fenetrePrincipale = fenetrePrincipale;
    }

    public void definirFabrique(Callback<Class<?>, Object> fabrique) {
        this.fabrique = fabrique;
    }

    public void afficherPrincipale() {
        preparer(fenetrePrincipale, Ecran.PRINCIPALE, charger(Ecran.PRINCIPALE));
        // Les écrans secondaires ne lui sont pas liés. L'arrêt attend la fin de la fermeture : pendant celle-ci, il la ferait échouer
        fenetrePrincipale.setOnHidden(fermeture -> Platform.runLater(Platform::exit));
        fenetrePrincipale.show();
    }

    /**
     * Ouvre un écran secondaire dans une nouvelle fenêtre, ou ramène devant celle déjà ouverte. Celle d'une
     * position est modale : la méthode ne rend la main qu'à sa fermeture.
     */
    public void ouvrir(Ecran ecran) {
        if (ecran == Ecran.PRINCIPALE) {
            fenetrePrincipale.toFront();
            return;
        }
        Stage ouverte = ouvertes.get(ecran);
        if (ouverte != null) {
            ouverte.setIconified(false);
            ouverte.toFront();
            return;
        }
        ouvrirFenetre(ecran, charger(ecran));
    }

    /** Ouvre la fenêtre de position, préparée pour modifier {@code position} ; rend la main à sa fermeture. */
    public void ouvrirPosition(Position position) {
        FXMLLoader chargeur = charger(Ecran.POSITION);
        chargeur.<ControleurPosition>getController().preparer(position);
        ouvrirFenetre(Ecran.POSITION, chargeur);
    }

    private void ouvrirFenetre(Ecran ecran, FXMLLoader chargeur) {
        Stage fenetre = new Stage();
        if (ecran == Ecran.POSITION) {
            fenetre.initOwner(fenetrePrincipale);
            fenetre.initModality(Modality.WINDOW_MODAL);
            fenetre.setResizable(false);
            preparer(fenetre, ecran, chargeur);
            fenetre.showAndWait();
        } else {
            // Sans propriétaire : une fenêtre liée à la principale resterait toujours devant elle et la cacherait
            preparer(fenetre, ecran, chargeur);
            ouvertes.put(ecran, fenetre);
            fenetre.setOnHidden(fermeture -> ouvertes.remove(ecran));
            fenetre.show();
            tenirDansEcran(fenetre);
        }
    }

    /** Une fenêtre plus grande que l'écran est ramenée à sa taille : sinon, son bas reste inaccessible. */
    private static void tenirDansEcran(Stage fenetre) {
        Rectangle2D ecran = Screen.getPrimary().getVisualBounds();
        fenetre.setWidth(Math.min(fenetre.getWidth(), ecran.getWidth()));
        fenetre.setHeight(Math.min(fenetre.getHeight(), ecran.getHeight()));
        fenetre.setX(Math.max(ecran.getMinX(), Math.min(fenetre.getX(), ecran.getMaxX() - fenetre.getWidth())));
        fenetre.setY(Math.max(ecran.getMinY(), Math.min(fenetre.getY(), ecran.getMaxY() - fenetre.getHeight())));
    }

    private FXMLLoader charger(Ecran ecran) {
        URL fichier = Navigation.class.getResource(DOSSIER_VUES + ecran.fichierFxml());
        if (fichier == null) {
            throw new ExceptionTechnique("Fenêtre FXML introuvable : " + ecran.fichierFxml(), null);
        }
        FXMLLoader chargeur = new FXMLLoader(fichier);
        chargeur.setControllerFactory(fabrique);
        try {
            chargeur.load();
        } catch (IOException e) {
            throw new ExceptionTechnique("Chargement de la fenêtre " + ecran.fichierFxml() + " impossible", e);
        }
        return chargeur;
    }

    private static void preparer(Stage fenetre, Ecran ecran, FXMLLoader chargeur) {
        Scene scene = new Scene(chargeur.<Parent>getRoot());
        scene.getStylesheets().add(Navigation.class.getResource(DOSSIER_VUES + "style.css").toExternalForm());
        fenetre.setTitle(ecran.titre());
        fenetre.setScene(scene);
    }
}
