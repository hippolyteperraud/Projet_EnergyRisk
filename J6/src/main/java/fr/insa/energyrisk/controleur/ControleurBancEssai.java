package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CalculScores;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.ia.ScoreBanc;
import fr.insa.energyrisk.modele.service.ServiceBancEssai;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

/**
 * UC7 : banc d'essai de l'IA, passé une seule fois (coût estimé avant lancement). Ses résultats enregistrés
 * s'affichent à l'ouverture ; ils se recalculent et s'exportent sans nouvel appel à l'IA.
 */
public class ControleurBancEssai {

    private static final Path DOSSIER_EXPORT = Path.of("data", "banc_essai");

    private final ServiceBancEssai banc;
    private final ExecuteurTaches executeur;
    private final BooleanProperty termine = new SimpleBooleanProperty(false);

    @FXML
    private Label libelleBanc;
    @FXML
    private Label libelleCoutEstime;
    @FXML
    private Button boutonLancer;
    @FXML
    private Button boutonRecalculer;
    @FXML
    private Button boutonExporter;
    @FXML
    private ProgressBar barreProgression;
    @FXML
    private TableView<ScoreBanc> tableScores;
    @FXML
    private TableView<ResultatBanc.Detail> tableDetails;
    @FXML
    private Label libelleSynthese;
    @FXML
    private ProgressIndicator indicateurActivite;

    public ControleurBancEssai(ServiceBancEssai banc, ExecuteurTaches executeur) {
        this.banc = banc;
        this.executeur = executeur;
    }

    private record Presentation(BancEssai banc, int restants, double cout, ResultatBanc resultat) {
    }

    @FXML
    private void initialize() {
        tableScores.getColumns().setAll(List.of(
                Affichage.colonne("Groupe", 85, ScoreBanc::groupe),
                Affichage.colonne("Détail", 215, s -> s.groupe().equals(CalculScores.PAR_NIVEAU) ? "Niveau " + s.libelle() : s.libelle()),
                Affichage.colonneNombre("Justes", 55, s -> String.valueOf(s.justes())),
                Affichage.colonneNombre("Appr.", 50, s -> String.valueOf(s.approchees())),
                Affichage.colonneNombre("Faux", 45, s -> String.valueOf(s.fausses())),
                Affichage.colonneNombre("Sans rép.", 75, s -> String.valueOf(s.sansReponse())),
                Affichage.colonneNombre("Taux", 70, s -> Affichage.pourcentage(s.taux()))));
        TableColumn<ResultatBanc.Detail, String> verdict = Affichage.colonne("Verdict", 75, ControleurBancEssai::verdict);
        verdict.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String valeur, boolean vide) {
                super.updateItem(valeur, vide);
                setText(vide ? null : valeur);
                getStyleClass().removeAll("verdict-juste", "verdict-approche", "verdict-faux");
                ResultatBanc.Detail d = vide ? null : getTableRow().getItem();
                if (d != null && d.repondue()) {
                    getStyleClass().add(ControleurAnalysteIA.styleVerdict(d.statut()));
                }
            }
        });
        tableDetails.getColumns().setAll(List.of(
                Affichage.colonne("Port.", 60, d -> d.question().portefeuille()),
                Affichage.colonne("Question", 190, d -> d.question().question().libelle()),
                Affichage.colonneNombre("Réponse de l'IA", 115, d -> d.repondue()
                        ? ControleurAnalysteIA.valeur(d.question().question(), d.echange().verification().valeurIA()) : "–"),
                Affichage.colonneNombre("Bonne réponse", 115, d -> ControleurAnalysteIA.valeur(d.question().question(), d.reference())),
                verdict));
        boutonLancer.disableProperty().bind(indicateurActivite.visibleProperty().or(termine));
        boutonRecalculer.disableProperty().bind(indicateurActivite.visibleProperty());
        boutonExporter.disableProperty().bind(indicateurActivite.visibleProperty());
        Affichage.rafraichirAuRetour(tableScores, this::actualiser);
        actualiser();
    }

    /** État du banc et résultats enregistrés, sans appel à l'IA ; pas pendant un passage, qui l'actualisera à sa fin. */
    private void actualiser() {
        if (!indicateurActivite.isVisible()) {
            executeur.executer(() -> new Presentation(banc.banc(), banc.restants(), banc.estimerCout(), banc.recalculer()),
                    this::presenter, libelleSynthese::setText, null);
        }
    }

    private void presenter(Presentation p) {
        int total = p.banc().questions().size();
        int portefeuilles = total / QuestionFermee.values().length;
        libelleBanc.setText("Banc « " + p.banc().version() + " » : les " + QuestionFermee.values().length + " questions de l'analyste, "
                + "posées sur " + portefeuilles + " portefeuilles figés de 2 à 12 positions, soit " + total + " questions, une seule fois. "
                + "La bonne réponse de chacune est connue à l'avance ; une réponse manquante compte comme ratée.");
        termine.set(p.restants() == 0);
        if (p.restants() == 0) {
            boutonLancer.setText("Banc déjà passé");
            libelleCoutEstime.setText("Banc terminé pour ce modèle et ce prompt : ses résultats sont enregistrés ci-dessous, "
                    + "aucun nouvel appel à l'IA n'est nécessaire.");
        } else {
            boolean partiel = p.restants() < total;
            boutonLancer.setText(partiel ? "Reprendre le banc…" : "Lancer le banc…");
            libelleCoutEstime.setText((partiel ? p.restants() + " questions sur " + total + " restent sans réponse. " : "")
                    + "Coût estimé : " + Affichage.nombre(p.cout(), 3) + " $ (tarif et budget de jetons dans les paramètres).");
        }
        afficher(p.resultat());
    }

    @FXML
    private void onLancer() {
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION, libelleCoutEstime.getText()
                + "\nLes questions sont envoyées au service d'IA ; le banc s'arrête si le budget de jetons est atteint."
                + " Une question déjà répondue n'est jamais reposée.", ButtonType.OK, ButtonType.CANCEL);
        confirmation.setHeaderText("Lancer le banc d'essai ?");
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        executeur.executerAvecProgression(banc::lancer, resultat -> actualiser(), barreProgression, indicateurActivite);
    }

    @FXML
    private void onRecalculer() {
        executeur.executer(banc::recalculer, this::afficher, indicateurActivite);
    }

    @FXML
    private void onExporter() {
        executeur.executer(() -> banc.exporter(DOSSIER_EXPORT), fichiers -> {
            Alert fait = new Alert(Alert.AlertType.INFORMATION, "Fichiers écrits : " + fichiers.stream()
                    .map(f -> f.toAbsolutePath().toString()).collect(Collectors.joining(", ")));
            fait.setHeaderText(null);
            fait.showAndWait();
        }, indicateurActivite);
    }

    private void afficher(ResultatBanc r) {
        tableScores.getItems().setAll(r.scores());
        tableDetails.getItems().setAll(r.details());
        ScoreBanc t = r.total();
        if (t.sansReponse() == t.questions()) {
            libelleSynthese.setText("Banc pas encore passé pour ce modèle et ce prompt.");
            return;
        }
        libelleSynthese.setText(t.justes() + " questions justes sur " + t.questions() + " (" + Affichage.pourcentage(t.taux()) + "), "
                + t.approchees() + " approchées, " + t.fausses() + " fausses, " + t.sansReponse() + " sans réponse. "
                + Affichage.nombre(r.jetons(), 0) + " jetons, " + Affichage.nombre(r.cout(), 3) + " $, "
                + Affichage.nombre(r.dureeMs() / 1000.0, 0) + " s.");
    }

    private static String verdict(ResultatBanc.Detail d) {
        if (d.repondue()) {
            return ControleurAnalysteIA.libelleVerdict(d.statut());
        }
        return d.echange() == null ? "–" : "erreur";
    }
}
