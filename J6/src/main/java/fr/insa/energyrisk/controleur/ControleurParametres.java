package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.service.ServiceParametres;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.util.StringConverter;

/** UC8 : réglage des paramètres ; les bornes sont celles du document 3. */
public class ControleurParametres {

    private final ServiceParametres parametres;

    @FXML
    private ChoiceBox<Double> choixConfiance;
    @FXML
    private Spinner<Integer> champHorizon;
    @FXML
    private Spinner<Integer> champFenetreRisque;
    @FXML
    private ChoiceBox<Frequence> choixFrequence;
    @FXML
    private Spinner<Integer> champFenetreCouverture;
    @FXML
    private TextField champModeleIA;
    @FXML
    private TextField champTarif;
    @FXML
    private TextField champBudget;
    @FXML
    private Button boutonEnregistrer;

    public ControleurParametres(ServiceParametres parametres) {
        this.parametres = parametres;
    }

    @FXML
    private void initialize() {
        choixConfiance.getItems().setAll(0.95, 0.99);
        choixConfiance.setConverter(new StringConverter<>() {
            @Override
            public String toString(Double valeur) {
                return valeur == null ? "" : Affichage.nombre(valeur * 100, 0) + " %";
            }

            @Override
            public Double fromString(String texte) {
                return null;
            }
        });
        choixFrequence.getItems().setAll(Frequence.values());
        choixFrequence.setConverter(new StringConverter<>() {
            @Override
            public String toString(Frequence frequence) {
                return frequence == null ? "" : frequence == Frequence.QUOTIDIENNE ? "quotidienne" : "hebdomadaire";
            }

            @Override
            public Frequence fromString(String texte) {
                return null;
            }
        });
        afficher(parametres.lire());
    }

    private void afficher(Parametres p) {
        choixConfiance.setValue(p.confiance());
        Affichage.champEntier(champHorizon, 1, 10, p.horizonJours(), 1);
        Affichage.champEntier(champFenetreRisque, 250, 2500, p.fenetreRisqueJours(), 50);
        choixFrequence.setValue(p.frequenceCouverture());
        Affichage.champEntier(champFenetreCouverture, 52, 260, p.fenetreCouvertureSemaines(), 1);
        champModeleIA.setText(p.modeleIA());
        champTarif.setText(Affichage.nombre(p.tarifMillionJetons(), 4));
        champBudget.setText(Integer.toString(p.budgetJetons()));
    }

    @FXML
    private void onEnregistrer() {
        double tarif = Affichage.lireNombre(champTarif.getText());
        double budget = Affichage.lireNombre(champBudget.getText());
        if (Double.isNaN(budget) || budget != Math.rint(budget) || budget > Integer.MAX_VALUE) {
            avertir("Le budget du banc d'essai doit être un nombre entier de jetons.");
            return;
        }
        Parametres nouveaux = new Parametres(choixConfiance.getValue(), champHorizon.getValue(),
                champFenetreRisque.getValue(), choixFrequence.getValue(), champFenetreCouverture.getValue(),
                champModeleIA.getText().strip(), tarif, (int) budget);
        try {
            parametres.enregistrer(nouveaux);
            ((Stage) boutonEnregistrer.getScene().getWindow()).close();
        } catch (ExceptionMetier erreur) {
            avertir(erreur.getMessage());
        }
    }

    @FXML
    private void onAnnuler() {
        ((Stage) boutonEnregistrer.getScene().getWindow()).close();
    }

    private static void avertir(String message) {
        Alert alerte = new Alert(Alert.AlertType.WARNING, message);
        alerte.setHeaderText("Paramètres non enregistrés");
        alerte.showAndWait();
    }
}
