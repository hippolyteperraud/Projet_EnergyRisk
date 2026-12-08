package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import javafx.concurrent.Task;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ProgressBar;

/**
 * Exécute un traitement long hors du fil de l'interface (une {@code Task} JavaFX), puis affiche
 * le résultat ou l'erreur sur le fil de l'interface.
 */
public class ExecuteurTaches {

    /** Pendant le travail, l'indicateur (facultatif) est visible. */
    public <T> void executer(Callable<T> travail, Consumer<T> succes, Node indicateur) {
        lancer(tache(travail, indicateur), succes, this::afficherErreur);
    }

    /**
     * Rafraîchissement : l'erreur va à {@code erreur}, pour être écrite dans la fenêtre. Pas d'alerte ici :
     * en se fermant, elle rendrait le focus à la fenêtre, qui se rafraîchirait et rouvrirait l'alerte, sans fin.
     */
    public <T> void executer(Callable<T> travail, Consumer<T> succes, Consumer<String> erreur, Node indicateur) {
        lancer(tache(travail, indicateur), succes, probleme -> {
            if (!(probleme instanceof ExceptionMetier)) {
                probleme.printStackTrace();
            }
            erreur.accept(String.valueOf(probleme.getMessage()));
        });
    }

    private <T> Task<T> tache(Callable<T> travail, Node indicateur) {
        Task<T> tache = new Task<>() {
            @Override
            protected T call() throws Exception {
                return travail.call();
            }
        };
        if (indicateur != null) {
            indicateur.visibleProperty().bind(tache.runningProperty());
        }
        return tache;
    }

    /**
     * Le travail signale son avancement (de 0 à 1), affiché par la barre de progression ; pendant le travail,
     * l'indicateur (facultatif) est visible.
     */
    public <T> void executerAvecProgression(Function<DoubleConsumer, T> travail, Consumer<T> succes,
                                            ProgressBar barre, Node indicateur) {
        Task<T> tache = new Task<>() {
            @Override
            protected T call() {
                return travail.apply(avancement -> updateProgress(avancement, 1.0));
            }
        };
        barre.progressProperty().bind(tache.progressProperty());
        if (indicateur != null) {
            indicateur.visibleProperty().bind(tache.runningProperty());
        }
        lancer(tache, succes, this::afficherErreur);
    }

    private <T> void lancer(Task<T> tache, Consumer<T> succes, Consumer<Throwable> echec) {
        tache.setOnSucceeded(evenement -> succes.accept(tache.getValue()));
        tache.setOnFailed(evenement -> echec.accept(tache.getException()));
        Thread fil = new Thread(tache, "energyrisk-tache");
        fil.setDaemon(true);
        fil.start();
    }

    /** Erreur métier : message pour l'utilisateur ; erreur technique : message, et trace dans la console. */
    private void afficherErreur(Throwable erreur) {
        Alert alerte;
        if (erreur instanceof ExceptionMetier) {
            alerte = new Alert(Alert.AlertType.WARNING, erreur.getMessage());
            alerte.setHeaderText(null);
        } else {
            erreur.printStackTrace();
            alerte = new Alert(Alert.AlertType.ERROR, String.valueOf(erreur.getMessage()));
            alerte.setHeaderText("Erreur technique");
        }
        alerte.showAndWait();
    }
}
