package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import fr.insa.energyrisk.modele.service.ServicePositions;
import java.util.List;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.util.StringConverter;

/**
 * UC2 : saisie ou modification d'une position. L'utilisateur saisit une quantité positive et un sens ;
 * le contrôleur en fait une quantité signée (positive : stock ou achat ; négative : livraison ou vente).
 */
public class ControleurPosition {

    private static final List<String> SENS_PHYSIQUE = List.of("Stock détenu", "Livraison promise");
    private static final List<String> SENS_CONTRAT = List.of("Achat", "Vente");

    private final ServicePositions positions;
    private Position enModification;

    @FXML
    private ComboBox<Instrument> choixInstrument;
    @FXML
    private ChoiceBox<String> choixSens;
    @FXML
    private TextField champQuantite;
    @FXML
    private Label libelleUnite;
    @FXML
    private Label libelleErreur;
    @FXML
    private Button boutonValider;

    public ControleurPosition(ServicePositions positions) {
        this.positions = positions;
    }

    @FXML
    private void initialize() {
        choixInstrument.setConverter(new StringConverter<>() {
            @Override
            public String toString(Instrument instrument) {
                return instrument == null ? "" : instrument.getLibelle()
                        + (instrument instanceof ContratATerme ? "  (contrat)" : "");
            }

            @Override
            public Instrument fromString(String texte) {
                return null;
            }
        });
        choixInstrument.valueProperty().addListener((o, avant, instrument) -> adapterAuType(instrument));
        List<Instrument> instruments = positions.instruments();
        choixInstrument.getItems().setAll(instruments);
        if (instruments.isEmpty()) {
            libelleErreur.setText("Aucun instrument : mettez d'abord à jour les données (menu Données).");
            boutonValider.setDisable(true);
        } else {
            choixInstrument.getSelectionModel().selectFirst();
        }
    }

    /** Prépare la modification d'une position existante : l'instrument ne change plus. */
    public void preparer(Position position) {
        enModification = position;
        choixInstrument.getSelectionModel().select(position.getInstrument());
        choixInstrument.setDisable(true);
        choixSens.getSelectionModel().select(position.getQuantite() > 0 ? 0 : 1);
        champQuantite.setText(Affichage.nombre(Math.abs(position.getQuantite()), 6));
    }

    private void adapterAuType(Instrument instrument) {
        boolean contrat = instrument instanceof ContratATerme;
        choixSens.getItems().setAll(contrat ? SENS_CONTRAT : SENS_PHYSIQUE);
        choixSens.getSelectionModel().selectFirst();
        libelleUnite.setText(instrument == null ? "" : contrat
                ? "contrats de " + Affichage.nombre(instrument.multiplicateur(), 0) + " " + instrument.getUnite() + "s"
                : instrument.getUnite() + "s");
    }

    @FXML
    private void onValider() {
        Instrument instrument = choixInstrument.getValue();
        double saisie = Affichage.lireNombre(champQuantite.getText());
        if (instrument == null) {
            libelleErreur.setText("Choisissez un instrument.");
            return;
        }
        if (!(saisie > 0)) {
            libelleErreur.setText(instrument instanceof ContratATerme
                    ? "Indiquez un nombre entier de contrats, supérieur à zéro."
                    : "Indiquez une quantité supérieure à zéro.");
            return;
        }
        double quantite = choixSens.getSelectionModel().getSelectedIndex() == 1 ? -saisie : saisie;
        try {
            if (enModification == null) {
                positions.ajouter(instrument.getCode(), quantite);
            } else {
                positions.modifier(enModification.getId(), quantite);
            }
            fermer();
        } catch (ExceptionMetier erreur) {
            libelleErreur.setText(erreur.getMessage());
        }
    }

    @FXML
    private void onAnnuler() {
        fermer();
    }

    private void fermer() {
        ((Stage) boutonValider.getScene().getWindow()).close();
    }
}
