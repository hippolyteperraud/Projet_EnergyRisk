package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.couverture.ComparaisonCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.ComparaisonCouverture.Ajustement;
import fr.insa.energyrisk.modele.domaine.couverture.EvaluationStrategie;
import fr.insa.energyrisk.modele.domaine.couverture.RisqueBase;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import fr.insa.energyrisk.modele.domaine.risque.ParametresRisque;
import fr.insa.energyrisk.modele.service.ServiceCouverture;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;

/**
 * UC4 : que risque le portefeuille, quelle couverture réduit le plus ce risque, que faudrait-il changer.
 * Tout se calcule à l'ouverture et au retour sur la fenêtre, avec les réglages des paramètres ; rien n'est modifié ici.
 */
public class ControleurCouverture {

    private final ServiceCouverture couverture;
    private final ExecuteurTaches executeur;
    private EvaluationStrategie retenue;

    @FXML
    private Label libelleSens;
    @FXML
    private Label valeurPhysique;
    @FXML
    private Label valeurContrats;
    @FXML
    private Label detailContrats;
    @FXML
    private Label valeurNette;
    @FXML
    private Label titrePerte;
    @FXML
    private Label valeurPerte;
    @FXML
    private Label detailPerte;
    @FXML
    private Label libelleResultat;
    @FXML
    private Label libelleAjustement;
    @FXML
    private TableView<EvaluationStrategie> tableCouvertures;
    @FXML
    private BarChart<Number, String> graphiquePertes;
    @FXML
    private TableView<RisqueBase> tableProduits;
    @FXML
    private Label libelleDefinitions;
    @FXML
    private Label libelleCalcul;
    @FXML
    private ProgressIndicator indicateurActivite;

    public ControleurCouverture(ServiceCouverture couverture, ExecuteurTaches executeur) {
        this.couverture = couverture;
        this.executeur = executeur;
    }

    @FXML
    private void initialize() {
        tableCouvertures.getColumns().setAll(List.of(
                Affichage.colonne("Couverture", 165, e -> e.proposition().strategie()),
                Affichage.colonne("Contrats à détenir", 170, e -> contrats(e.proposition().positions())),
                Affichage.colonneNombre("Perte possible (VaR)", 135, e -> Affichage.dollars(e.historique().var())),
                Affichage.colonneNombre("Pire cas (CVaR)", 115, e -> Affichage.dollars(e.historique().cvar())),
                Affichage.colonneNombre("Efficacité", 80, e -> Affichage.pourcentage(e.proposition().efficacite()))));
        tableCouvertures.setRowFactory(table -> new TableRow<>() {
            @Override
            protected void updateItem(EvaluationStrategie e, boolean vide) {
                super.updateItem(e, vide);
                getStyleClass().remove("ligne-retenue");
                if (!vide && e == retenue) {
                    getStyleClass().add("ligne-retenue");
                }
            }
        });
        tableProduits.getColumns().setAll(List.of(
                Affichage.colonne("Produit", 260, r -> r.produit().getLibelle()),
                Affichage.colonneNombre("Écart type sans contrat", 170, r -> Affichage.dollars(r.ecartTypeNonCouvert())),
                Affichage.colonneNombre("Écart type restant", 150, r -> Affichage.dollars(r.ecartTypeResiduel())),
                Affichage.colonneNombre("Réduction", 100, r -> r.ecartTypeNonCouvert() == 0 ? "–"
                        : Affichage.pourcentage(1 - r.ecartTypeResiduel() / r.ecartTypeNonCouvert()))));
        graphiquePertes.setAnimated(false);
        Affichage.rafraichirAuRetour(tableCouvertures, this::calculer);
        calculer();
    }

    /** Une panne s'affiche dans la fenêtre : une alerte, en rendant le focus, se rouvrirait sans fin. */
    private void calculer() {
        if (!indicateurActivite.isVisible()) {
            executeur.executer(() -> new Etat(couverture.comparer(), couverture.parametres().risque()),
                    this::afficher, this::afficherErreur, indicateurActivite);
        }
    }

    private record Etat(ComparaisonCouverture comparaison, ParametresRisque parametres) {
    }

    private void afficherErreur(String message) {
        libelleSens.setText(message);
        libelleResultat.setText("–");
        libelleAjustement.setText("");
        tableCouvertures.getItems().clear();
        tableProduits.getItems().clear();
        graphiquePertes.getData().clear();
    }

    private void afficher(Etat etat) {
        ComparaisonCouverture c = etat.comparaison();
        retenue = c.meilleure();
        EvaluationStrategie reference = c.actuelle() == null ? c.sans() : c.actuelle();
        libelleSens.setText(sens(c.expositionPhysique()));

        valeurPhysique.setText(Affichage.dollars(c.expositionPhysique()));
        valeurContrats.setText(Affichage.dollars(c.expositionCouverture()));
        detailContrats.setText(c.actuelle() == null ? "aucun contrat" : contrats(c.actuelle().proposition().positions()));
        valeurNette.setText(Affichage.dollars(c.expositionPhysique() + c.expositionCouverture()));
        titrePerte.setText("Perte possible aujourd'hui (" + seuil(etat.parametres()) + ")");
        valeurPerte.setText(Affichage.dollars(reference.historique().var()));
        detailPerte.setText("sans aucun contrat : " + Affichage.dollars(c.sans().historique().var()));

        libelleDefinitions.setText(definitions(etat.parametres()));
        libelleResultat.setText(resultat(c));
        libelleAjustement.setText(ajustement(c));

        List<EvaluationStrategie> lignes = new ArrayList<>(c.evaluations());
        if (c.actuelle() != null) {
            lignes.add(1, c.actuelle());
        }
        tableCouvertures.getItems().setAll(lignes);
        tableCouvertures.refresh();
        XYChart.Series<Number, String> serie = new XYChart.Series<>();
        // Barres horizontales : la première ligne du tableau en haut du graphique
        for (int i = lignes.size() - 1; i >= 0; i--) {
            serie.getData().add(new XYChart.Data<>(lignes.get(i).historique().var(), lignes.get(i).proposition().strategie()));
        }
        graphiquePertes.getData().setAll(List.of(serie));
        tableProduits.getItems().setAll(c.varianceMinimale().proposition().risqueBase());

        String frequence = c.frequence() == Frequence.QUOTIDIENNE ? "quotidiennes" : "hebdomadaires";
        libelleCalcul.setText("Contrats et efficacité : " + c.observations() + " variations " + frequence + ", du "
                + Affichage.date(c.debut()) + " au " + Affichage.date(c.fin()) + ". Pertes : "
                + reference.historique().observations() + " jours (méthode historique) ; sur des périodes différentes, "
                + "la plus petite perte et la meilleure efficacité peuvent ne pas coïncider. Réglages : voir Paramètres.");
    }

    private static String sens(double physique) {
        return physique >= 0
                ? "Vos positions physiques perdent de la valeur quand les prix baissent. Des contrats vendus gagnent "
                + "alors ce qu'elles perdent : c'est le principe de la couverture."
                : "Vos positions physiques perdent de la valeur quand les prix montent. Des contrats achetés gagnent "
                + "alors ce qu'elles perdent : c'est le principe de la couverture.";
    }

    private String resultat(ComparaisonCouverture c) {
        if (retenue.proposition().positions().isEmpty()) {
            return "Aucun contrat proposé : vos positions sont plus petites qu'un demi-contrat.";
        }
        return "La plus petite perte possible : " + Affichage.dollars(retenue.historique().var()) + " au lieu de "
                + Affichage.dollars(c.sans().historique().var()) + " sans aucun contrat, avec "
                + contrats(retenue.proposition().positions()) + " (" + retenue.proposition().strategie().toLowerCase() + ").";
    }

    private static String ajustement(ComparaisonCouverture c) {
        List<Ajustement> ajustements = c.ajustements();
        if (ajustements.isEmpty()) {
            return c.actuelle() == null ? "" : "Vos contrats actuels sont déjà ceux-là : rien à changer.";
        }
        return (c.actuelle() == null ? "Vous n'avez aucun contrat. Pour y arriver : " : "Depuis vos contrats actuels, il faudrait : ")
                + ajustements.stream().map(ControleurCouverture::geste).collect(Collectors.joining(", "))
                + ". Rien n'est modifié ici : les contrats s'ajoutent dans l'écran principal.";
    }

    /** « acheter 3 CL », « vendre 2 HO ». */
    private static String geste(Ajustement a) {
        return (a.nombre() > 0 ? "acheter " : "vendre ") + Math.abs(a.nombre()) + " " + a.contrat().getCode();
    }

    /** Ce que veulent dire les colonnes, avec le niveau de confiance et l'horizon en vigueur. */
    private static String definitions(ParametresRisque p) {
        String fois = Affichage.nombre(Math.round((1 - p.confiance()) * 100), 0);
        String duree = p.horizonJours() == 1 ? "en 1 jour" : "en " + p.horizonJours() + " jours";
        return "Perte possible (VaR) : " + duree + ", une perte plus forte n'arrive que " + fois + " fois sur 100. "
                + "Pire cas (CVaR) : la perte moyenne ces fois-là. "
                + "Efficacité : part de la variance supprimée par les contrats (100 % = plus aucune variation).";
    }

    /** « 95 %, 1 j ». */
    private static String seuil(ParametresRisque p) {
        return Affichage.nombre(p.confiance() * 100, 2) + " %, " + p.horizonJours() + " j";
    }

    /** « CL -16 ; HO -20 », ou « aucun ». */
    private static String contrats(List<Position> positions) {
        return positions.isEmpty() ? "aucun" : positions.stream()
                .map(p -> p.getInstrument().getCode() + " " + Affichage.nombre(p.getQuantite(), 0))
                .collect(Collectors.joining(" ; "));
    }
}
