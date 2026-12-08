package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.risque.Contribution;
import fr.insa.energyrisk.modele.domaine.risque.ParametresRisque;
import fr.insa.energyrisk.modele.domaine.risque.ResultatRisque;
import fr.insa.energyrisk.modele.service.ServiceRisque;
import java.util.ArrayList;
import java.util.List;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableView;
import javafx.scene.layout.GridPane;

/** UC3 : VaR et CVaR par les deux méthodes, distribution des pertes, contributions, corrélations. */
public class ControleurRisque {

    private final ServiceRisque risque;
    private final ExecuteurTaches executeur;

    @FXML
    private TableView<ResultatRisque> tableMethodes;
    @FXML
    private HistogrammePertes graphiquePertes;
    @FXML
    private Label libelleVarHistorique;
    @FXML
    private Label libelleVarParametrique;
    @FXML
    private TableView<LigneContribution> tableContributions;
    @FXML
    private GridPane grilleCorrelations;
    @FXML
    private Label libellePeriode;
    @FXML
    private ProgressIndicator indicateurActivite;

    public ControleurRisque(ServiceRisque risque, ExecuteurTaches executeur) {
        this.risque = risque;
        this.executeur = executeur;
    }

    /** Contributions d'un instrument à la CVaR, par les deux méthodes. */
    record LigneContribution(Instrument instrument, Contribution historique, Contribution parametrique) {
    }

    private record Etat(List<ResultatRisque> resultats, Covariance correlations, ParametresRisque parametres) {
    }

    @FXML
    private void initialize() {
        tableMethodes.getColumns().setAll(List.of(
                Affichage.colonne("Méthode", 120, ResultatRisque::methode),
                Affichage.colonneNombre("VaR", 130, r -> Affichage.dollars(r.var())),
                Affichage.colonneNombre("CVaR", 130, r -> Affichage.dollars(r.cvar())),
                Affichage.colonne("Période", 200, r -> Affichage.date(r.debut()) + " – " + Affichage.date(r.fin())),
                Affichage.colonneNombre("Observations", 100, r -> Affichage.nombre(r.observations(), 0))));
        tableContributions.getColumns().setAll(List.of(
                Affichage.colonne("Instrument", 200, l -> l.instrument().getLibelle()),
                Affichage.colonneNombre("Historique", 120, l -> Affichage.dollars(l.historique().valeur())),
                Affichage.colonneNombre("Part", 70, l -> Affichage.pourcentage(l.historique().part())),
                Affichage.colonneNombre("Paramétrique", 120, l -> Affichage.dollars(l.parametrique().valeur())),
                Affichage.colonneNombre("Part", 70, l -> Affichage.pourcentage(l.parametrique().part()))));
        Affichage.rafraichirAuRetour(tableMethodes, this::onRecalculer);
        onRecalculer();
    }

    @FXML
    private void onRecalculer() {
        executeur.executer(() -> new Etat(risque.mesurer(), risque.correlations(), risque.parametres()),
                this::afficher, this::afficherIndisponible, indicateurActivite);
    }

    /** Sans positions ou sans données suffisantes : le message remplace les résultats précédents. */
    private void afficherIndisponible(String message) {
        tableMethodes.getItems().clear();
        tableContributions.getItems().clear();
        graphiquePertes.vider();
        graphiquePertes.setTitle("Distribution des pertes historiques");
        libelleVarHistorique.setText("VaR historique : –");
        libelleVarParametrique.setText("VaR paramétrique : –");
        grilleCorrelations.getChildren().clear();
        libellePeriode.setText(message);
    }

    private void afficher(Etat etat) {
        ResultatRisque historique = etat.resultats().get(0);
        ResultatRisque parametrique = etat.resultats().get(1);
        ParametresRisque p = etat.parametres();
        tableMethodes.getItems().setAll(etat.resultats());
        libellePeriode.setText("Confiance " + Affichage.nombre(p.confiance() * 100, 2) + " %, horizon "
                + p.horizonJours() + " jour(s), fenêtre de " + p.fenetreJours() + " jours : "
                + historique.observations() + " variations quotidiennes communes, du "
                + Affichage.date(historique.debut()) + " au " + Affichage.date(historique.fin())
                + ". Pertes positives, en dollars. Paramétrique : loi normale de moyenne nulle.");
        List<LigneContribution> lignes = new ArrayList<>();
        for (int m = 0; m < historique.contributions().size(); m++) {
            Contribution h = historique.contributions().get(m);
            lignes.add(new LigneContribution(h.instrument(), h, parametrique.contributions().get(m)));
        }
        tableContributions.getItems().setAll(lignes);
        afficherHistogramme(historique, parametrique);
        afficherCorrelations(etat.correlations());
    }

    /** Histogramme des pertes historiques, avec un trait par VaR, rappelée à côté de sa légende. */
    private void afficherHistogramme(ResultatRisque historique, ResultatRisque parametrique) {
        graphiquePertes.afficher(historique.pertes(), historique.var(), parametrique.var());
        graphiquePertes.setTitle("Pertes historiques sur " + historique.pertes().length + " fenêtres");
        libelleVarHistorique.setText("VaR historique : " + Affichage.dollars(historique.var()));
        libelleVarParametrique.setText("VaR paramétrique : " + Affichage.dollars(parametrique.var()));
    }

    /** Carte des corrélations : pétrole pour une corrélation positive, corail pour une négative. */
    private void afficherCorrelations(Covariance correlations) {
        grilleCorrelations.getChildren().clear();
        List<Instrument> instruments = correlations.instruments();
        for (int i = 0; i < instruments.size(); i++) {
            grilleCorrelations.add(entete(instruments.get(i).getCode()), i + 1, 0);
            grilleCorrelations.add(entete(instruments.get(i).getCode()), 0, i + 1);
            for (int j = 0; j < instruments.size(); j++) {
                double rho = correlations.correlation(instruments.get(i), instruments.get(j));
                Label cellule = new Label(Affichage.decimales(rho, 4));
                cellule.setMinSize(64, 30);
                cellule.setAlignment(Pos.CENTER);
                String couleur = rho >= 0 ? "31, 74, 71" : "210, 105, 75";
                cellule.setStyle("-fx-background-color: rgba(" + couleur + ", " + Affichage.nombreAnglais(Math.abs(rho))
                        + "); -fx-text-fill: " + (Math.abs(rho) > 0.55 ? "white" : "#152D2B") + ";");
                grilleCorrelations.add(cellule, j + 1, i + 1);
            }
        }
    }

    private static Label entete(String texte) {
        Label label = new Label(texte);
        label.setMinSize(64, 30);
        label.setAlignment(Pos.CENTER);
        label.getStyleClass().add("sous-titre");
        return label;
    }
}
