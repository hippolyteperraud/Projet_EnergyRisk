package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.marche.EtatSerie;
import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;
import fr.insa.energyrisk.modele.domaine.marche.ResumeSerie;
import fr.insa.energyrisk.modele.domaine.portefeuille.LignePosition;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import fr.insa.energyrisk.modele.domaine.portefeuille.SynthesePortefeuille;
import fr.insa.energyrisk.modele.domaine.risque.ParametresRisque;
import fr.insa.energyrisk.modele.domaine.risque.ResultatRisque;
import fr.insa.energyrisk.modele.service.ServiceCouverture;
import fr.insa.energyrisk.modele.service.ServiceDonnees;
import fr.insa.energyrisk.modele.service.ServicePositions;
import fr.insa.energyrisk.modele.service.ServiceRisque;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;

/**
 * Écran principal (EF-U1) : positions valorisées, totaux, VaR et CVaR historiques, efficacité de la
 * couverture actuelle, date des dernières données et leur mise à jour, accès à chaque écran.
 */
public class ControleurPrincipal {

    private final ServicePositions positions;
    private final ServiceRisque risque;
    private final ServiceCouverture couverture;
    private final ServiceDonnees donnees;
    private final Navigation navigation;
    private final ExecuteurTaches executeur;

    @FXML
    private TableView<LignePosition> tablePositions;
    @FXML
    private Label libelleTotaux;
    @FXML
    private Label libelleVaR;
    @FXML
    private Label libelleCVaR;
    @FXML
    private Label libelleEfficacite;
    @FXML
    private Label libelleSources;
    @FXML
    private Button boutonMiseAJour;
    @FXML
    private ProgressIndicator indicateurActivite;

    public ControleurPrincipal(ServicePositions positions, ServiceRisque risque, ServiceCouverture couverture,
                               ServiceDonnees donnees, Navigation navigation, ExecuteurTaches executeur) {
        this.positions = positions;
        this.risque = risque;
        this.couverture = couverture;
        this.donnees = donnees;
        this.navigation = navigation;
        this.executeur = executeur;
    }

    @FXML
    private void initialize() {
        tablePositions.getColumns().setAll(List.of(
                Affichage.colonne("Type", 110, l -> l.position().estCouverture() ? "Couverture" : "Physique"),
                Affichage.colonne("Instrument", 260, l -> l.position().getInstrument().getLibelle()),
                Affichage.colonneNombre("Quantité", 120, l -> Affichage.nombre(l.position().getQuantite(), 6)),
                Affichage.colonne("Unité", 110, l -> l.position().estCouverture()
                        ? "contrat(s)" : l.position().getInstrument().getUnite()),
                Affichage.colonneNombre("Prix ($/unité)", 120, l -> Affichage.prix(l.prix())),
                Affichage.colonneNombre("Exposition", 150, l -> Affichage.dollars(l.exposition()))));
        tablePositions.setRowFactory(table -> {
            TableRow<LignePosition> ligne = new TableRow<>();
            ligne.setOnMouseClicked(clic -> {
                if (clic.getClickCount() == 2 && !ligne.isEmpty()) {
                    onModifierPosition();
                }
            });
            return ligne;
        });
        boutonMiseAJour.disableProperty().bind(indicateurActivite.visibleProperty());
        Affichage.rafraichirAuRetour(tablePositions, this::rafraichir);
        rafraichir();
    }

    public void rafraichir() {
        executeur.executer(() -> new Etat(positions.synthese(), donnees.etatSeries(), risque.parametres(),
                risqueSiDisponible(), couverture.efficaciteActuelle()), this::afficher, libelleSources::setText,
                indicateurActivite);
    }

    /** Sans positions ou sans données suffisantes, l'écran principal affiche « – » au lieu d'un message. */
    private ResultatRisque risqueSiDisponible() {
        try {
            return risque.mesurer().get(0);
        } catch (ExceptionMetier indisponible) {
            return null;
        }
    }

    private record Etat(SynthesePortefeuille synthese, List<EtatSerie> series, ParametresRisque parametres,
                        ResultatRisque historique, OptionalDouble efficacite) {
    }

    private void afficher(Etat etat) {
        SynthesePortefeuille synthese = etat.synthese();
        Position choisie = selection();
        tablePositions.getItems().setAll(synthese.lignes());
        if (choisie != null) {
            synthese.lignes().stream().filter(l -> l.position().getId() == choisie.getId()).findFirst()
                    .ifPresent(l -> tablePositions.getSelectionModel().select(l));
        }
        libelleTotaux.setText("Exposition physique : " + Affichage.dollars(synthese.totalPhysique())
                + "     Couverture : " + Affichage.dollars(synthese.totalCouverture())
                + "     Nette : " + Affichage.dollars(synthese.totalNet()));
        ParametresRisque p = etat.parametres();
        String seuil = Affichage.nombre(p.confiance() * 100, 2) + " %, " + p.horizonJours() + " j";
        ResultatRisque h = etat.historique();
        libelleVaR.setText("VaR " + seuil + " : " + (h == null ? "–" : Affichage.dollars(h.var())));
        libelleCVaR.setText("CVaR : " + (h == null ? "–" : Affichage.dollars(h.cvar())));
        libelleEfficacite.setText("Efficacité de la couverture : "
                + (etat.efficacite().isPresent() ? Affichage.efficacite(etat.efficacite().getAsDouble()) : "–"));
        libelleSources.setText("Derniers prix : FRED " + Affichage.date(dernier(etat.series(), "FRED"))
                + ", EIA " + Affichage.date(dernier(etat.series(), "EIA"))
                + (dernier(etat.series(), "Yahoo") == null ? "" : ", Yahoo " + Affichage.date(dernier(etat.series(), "Yahoo"))));
    }

    private static LocalDate dernier(List<EtatSerie> series, String source) {
        return series.stream().filter(s -> s.source().equals(source)).map(EtatSerie::dernierPrix)
                .filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
    }

    /** UC1 : le pipeline Python complète les prix FRED, EIA et Yahoo. */
    @FXML
    private void onMettreAJour() {
        executeur.executer(donnees::mettreAJour, resume -> {
            rafraichir();
            informer(resume(resume));
        }, indicateurActivite);
    }

    private static String resume(ResumeMiseAJour resume) {
        int ajoutes = resume.series().stream().mapToInt(ResumeSerie::ajoutees).sum();
        int ecartes = resume.series().stream().mapToInt(ResumeSerie::ecartees).sum();
        return "Mise à jour terminée en " + Affichage.nombre(resume.dureeSecondes(), 1) + " s : "
                + Affichage.nombre(ajoutes, 0) + " prix ajoutés, " + Affichage.nombre(ecartes, 0) + " observations écartées.";
    }

    @FXML
    private void onAjouterPosition() {
        navigation.ouvrir(Ecran.POSITION);
        rafraichir();
    }

    @FXML
    private void onModifierPosition() {
        Position position = selection();
        if (position == null) {
            informer("Sélectionnez d'abord une position dans le tableau.");
            return;
        }
        navigation.ouvrirPosition(position);
        rafraichir();
    }

    @FXML
    private void onSupprimerPosition() {
        Position position = selection();
        if (position == null) {
            informer("Sélectionnez d'abord une position dans le tableau.");
            return;
        }
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Supprimer la position " + position.getInstrument().getLibelle() + " ("
                        + Affichage.nombre(position.getQuantite(), 6) + ") ?", ButtonType.OK, ButtonType.CANCEL);
        confirmation.setHeaderText(null);
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            executeur.executer(() -> {
                positions.supprimer(position.getId());
                return null;
            }, rien -> rafraichir(), indicateurActivite);
        }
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

    private Position selection() {
        LignePosition ligne = tablePositions.getSelectionModel().getSelectedItem();
        return ligne == null ? null : ligne.position();
    }

    private static void informer(String message) {
        Alert alerte = new Alert(Alert.AlertType.INFORMATION, message);
        alerte.setHeaderText(null);
        alerte.showAndWait();
    }
}
