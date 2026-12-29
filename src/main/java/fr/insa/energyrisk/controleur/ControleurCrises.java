package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.crise.CriseHistorique;
import fr.insa.energyrisk.modele.domaine.crise.PerteParPosition;
import fr.insa.energyrisk.modele.domaine.crise.PointValeur;
import fr.insa.energyrisk.modele.domaine.crise.ResultatCrise;
import fr.insa.energyrisk.modele.service.ServiceCrises;
import java.util.List;
import javafx.fxml.FXML;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Alert;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableView;

/** UC5 : crise historique (prédéfinie, bornes modifiables) rejouée sur le portefeuille actuel. */
public class ControleurCrises {

    private final ServiceCrises crises;
    private final ExecuteurTaches executeur;

    @FXML
    private ComboBox<CriseHistorique> choixCrise;
    @FXML
    private DatePicker dateDebut;
    @FXML
    private DatePicker dateFin;
    @FXML
    private LineChart<String, Number> graphiqueValeur;
    @FXML
    private Label libelleSynthese;
    @FXML
    private TableView<PerteParPosition> tablePertes;
    @FXML
    private ProgressIndicator indicateurActivite;

    public ControleurCrises(ServiceCrises crises, ExecuteurTaches executeur) {
        this.crises = crises;
        this.executeur = executeur;
    }

    @FXML
    private void initialize() {
        choixCrise.getItems().setAll(crises.crisesPredefinies());
        choixCrise.valueProperty().addListener((o, avant, crise) -> {
            if (crise != null) {
                dateDebut.setValue(crise.getDebut());
                dateFin.setValue(crise.getFin());
            }
        });
        choixCrise.getSelectionModel().selectFirst();
        tablePertes.getColumns().setAll(List.of(
                Affichage.colonne("Instrument", 260, p -> p.instrument().getLibelle()),
                Affichage.colonneNombre("Perte finale (avec couverture)", 220, p -> Affichage.dollars(p.perte()))));
        graphiqueValeur.setAnimated(false);
        graphiqueValeur.setCreateSymbols(false);
    }

    @FXML
    private void onRejouerHistorique() {
        CriseHistorique choisie = choixCrise.getValue();
        if (choisie == null || dateDebut.getValue() == null || dateFin.getValue() == null) {
            avertir("Choisissez une crise et une période.");
            return;
        }
        CriseHistorique crise = new CriseHistorique(choisie.getNom(), dateDebut.getValue(), dateFin.getValue());
        executeur.executer(() -> crises.evaluer(crise), this::afficher, indicateurActivite);
    }

    private void afficher(ResultatCrise r) {
        StringBuilder texte = new StringBuilder(r.nom()).append(" : du ").append(Affichage.date(r.debut())).append(" au ")
                .append(Affichage.date(r.fin())).append(", ").append(r.observations()).append(" variations quotidiennes.");
        texte.append("\nSans couverture : perte finale ").append(Affichage.dollars(r.perteFinaleSans()))
                .append(", perte maximale ").append(Affichage.dollars(r.perteMaxSans()))
                .append(".\nAvec la couverture actuelle : perte finale ").append(Affichage.dollars(r.perteFinaleAvec()))
                .append(", perte maximale ").append(Affichage.dollars(r.perteMaxAvec())).append('.');
        r.efficacite().ifPresent(e -> texte.append("\nEfficacité de la couverture pendant la crise : ")
                .append(Affichage.pourcentage(e)).append('.'));
        texte.append("\nPertes positives, gains négatifs ; expositions actuelles, contrats valorisés au spot.");
        libelleSynthese.setText(texte.toString());
        tablePertes.getItems().setAll(r.pertesParPosition());
        graphiqueValeur.getData().setAll(List.of(serie("Sans couverture", r.trajectoireSans()),
                serie("Avec couverture", r.trajectoireAvec())));
        graphiqueValeur.setTitle("Variation de valeur du portefeuille depuis le début de la crise ($)");
    }

    private static XYChart.Series<String, Number> serie(String nom, List<PointValeur> points) {
        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        serie.setName(nom);
        serie.getData().setAll(points.stream()
                .map(p -> new XYChart.Data<String, Number>(Affichage.date(p.date()), p.valeur())).toList());
        return serie;
    }

    private static void avertir(String message) {
        Alert alerte = new Alert(Alert.AlertType.WARNING, message);
        alerte.setHeaderText(null);
        alerte.showAndWait();
    }
}
