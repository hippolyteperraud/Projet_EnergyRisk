package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.EstimationCout;
import fr.insa.energyrisk.modele.domaine.ia.LancementComparaison;
import fr.insa.energyrisk.modele.domaine.ia.ModeleIA;
import fr.insa.energyrisk.modele.domaine.ia.QuestionBanc;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.ia.ResultatComparaison;
import fr.insa.energyrisk.modele.domaine.ia.ScoreBanc;
import fr.insa.energyrisk.modele.domaine.ia.StatutVerification;
import fr.insa.energyrisk.modele.service.ServiceBancEssai;
import fr.insa.energyrisk.modele.service.ServiceComparaisonModeles;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;

/**
 * UC7 : banc d'essai de l'IA, lisible d'un coup d'œil. Une ligne par réponse : la question, l'IA, sa température, sa
 * réponse, la bonne réponse, le verdict (juste, arrondi, faux) et le prix ; en dessous, la question telle qu'envoyée,
 * pourquoi la bonne réponse est celle-là et le raisonnement de l'IA. Un test se lance au prix affiché d'avance et ne
 * repaie jamais une question déjà faite ; à l'ouverture, tout est relu dans la base, sans appel à l'IA.
 */
public class ControleurBancEssai {

    private static final String TOUTES = "Toutes les IA";
    private static final Path DOSSIER_EXPORT = Path.of("data", "comparaison_ia");

    private final ServiceBancEssai banc;
    private final ServiceComparaisonModeles comparaison;
    private final ExecuteurTaches executeur;
    private ResultatComparaison resultat;
    private boolean premiereFois = true;

    @FXML
    private ComboBox<String> choixAffichage;
    @FXML
    private CheckBox caseProblemes;
    @FXML
    private ComboBox<String> choixTest;
    @FXML
    private Button boutonLancer;
    @FXML
    private Button boutonExporter;
    @FXML
    private ProgressBar barreProgression;
    @FXML
    private ProgressIndicator indicateurActivite;
    @FXML
    private Label libelleBilan;
    @FXML
    private TableView<Ligne> tableDetails;
    @FXML
    private TextArea zoneDetail;

    public ControleurBancEssai(ServiceBancEssai banc, ServiceComparaisonModeles comparaison, ExecuteurTaches executeur) {
        this.banc = banc;
        this.comparaison = comparaison;
        this.executeur = executeur;
    }

    /** Une réponse d'une IA à une question du banc, avec les tarifs de cette IA. */
    private record Ligne(QuestionBanc question, double reference, String ia, ModeleIA tarifs, ResultatBanc.Detail detail) {

        EchangeIA echange() {
            return detail.echange();
        }

        boolean bonne() {
            return detail.statut() == StatutVerification.JUSTE;
        }

        double prix() {
            return tarifs.cout(echange().reponse());
        }
    }

    private record Presentation(ResultatComparaison resultat, List<String> modeles, String actif) {
    }

    @FXML
    private void initialize() {
        TableColumn<Ligne, String> verdict = Affichage.colonne("Verdict", 75, ControleurBancEssai::verdict);
        verdict.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String valeur, boolean vide) {
                super.updateItem(valeur, vide);
                setText(vide ? null : valeur);
                getStyleClass().removeAll("verdict-juste", "verdict-approche", "verdict-faux");
                Ligne l = vide ? null : getTableRow().getItem();
                if (l != null) {
                    getStyleClass().add(l.detail().repondue() ? ControleurAnalysteIA.styleVerdict(l.detail().statut()) : "verdict-faux");
                }
            }
        });
        tableDetails.getColumns().setAll(List.of(
                Affichage.colonne("Question", 270, l -> l.question().portefeuille() + " · " + l.question().question().libelle()),
                Affichage.colonne("IA", 120, Ligne::ia),
                Affichage.colonne("Température", 95, l -> temperature(l.echange())),
                Affichage.colonne("Réponse de l'IA", 200, ControleurBancEssai::reponse),
                Affichage.colonne("Bonne réponse", 200, ControleurBancEssai::bonneReponse),
                verdict,
                Affichage.colonneNombre("Prix", 80, l -> ControleurComparaisonIA.prix(l.prix()))));
        tableDetails.getSelectionModel().selectedItemProperty().addListener((o, avant, l) -> afficherDetail(l));
        choixAffichage.setOnAction(e -> filtrer());
        caseProblemes.selectedProperty().addListener((o, avant, apres) -> filtrer());
        boutonLancer.disableProperty().bind(indicateurActivite.visibleProperty());
        boutonExporter.disableProperty().bind(indicateurActivite.visibleProperty());
        Affichage.rafraichirAuRetour(libelleBilan, this::actualiser);
        actualiser();
    }

    /** Réponses enregistrées de toutes les IA, et IA proposées au test ; aucun appel. Pas pendant un test. */
    private void actualiser() {
        if (!indicateurActivite.isVisible()) {
            executeur.executer(() -> new Presentation(comparaison.comparer(),
                    comparaison.modelesProposes().stream().map(ModeleIA::nom).toList(), banc.modele()),
                    this::presenter, libelleBilan::setText, null);
        }
    }

    private void presenter(Presentation p) {
        resultat = p.resultat();
        List<String> affichages = new ArrayList<>(List.of(TOUTES));
        resultat.classement().forEach(l -> affichages.add(l.nom()));
        String vu = choixAffichage.getValue();
        if (!choixAffichage.getItems().equals(affichages)) {
            choixAffichage.getItems().setAll(affichages);
        }
        choixAffichage.setValue(affichages.contains(vu) ? vu : TOUTES);
        if (!choixTest.getItems().equals(p.modeles())) {
            choixTest.getItems().setAll(p.modeles());
        }
        if (premiereFois || choixTest.getValue() == null) {
            premiereFois = false;
            choixTest.setValue(p.actif());
        }
        filtrer();
    }

    /** Les réponses de l'IA affichée (ou de toutes), question par question ; seulement celles qui ne sont pas justes si demandé. */
    private void filtrer() {
        if (resultat == null) {
            return;
        }
        String vue = Objects.requireNonNullElse(choixAffichage.getValue(), TOUTES);
        Map<String, ModeleIA> tarifs = new LinkedHashMap<>();
        resultat.classement().forEach(l -> tarifs.put(l.nom(), l.modele()));
        List<Ligne> lignes = new ArrayList<>();
        for (ResultatComparaison.LigneQuestion q : resultat.questions()) {
            q.parModele().forEach((ia, d) -> {
                Ligne l = new Ligne(q.question(), q.reference(), ia, tarifs.get(ia), d);
                if (d.echange() != null && (vue.equals(TOUTES) || vue.equals(ia)) && !(caseProblemes.isSelected() && l.bonne())) {
                    lignes.add(l);
                }
            });
        }
        int choisie = tableDetails.getSelectionModel().getSelectedIndex();
        tableDetails.getItems().setAll(lignes);
        if (!lignes.isEmpty()) {
            tableDetails.getSelectionModel().select(choisie >= 0 && choisie < lignes.size() ? choisie : 0);
        } else {
            zoneDetail.clear();
        }
        libelleBilan.setText(bilan(vue));
    }

    /** Une ligne par IA : justes, arrondies, fausses, prix et température. */
    private String bilan(String vue) {
        if (resultat.vide()) {
            return "Aucune IA n'a encore passé ce test. Choisissez-en une dans « Tester l'IA », puis « Lancer… » : "
                    + "le prix s'affiche avant tout appel.";
        }
        return resultat.classement().stream().filter(l -> vue.equals(TOUTES) || vue.equals(l.nom())).map(l -> {
            ScoreBanc t = l.resultat().total();
            String texte = l.nom() + " : " + accord(t.justes(), "juste") + ", " + accord(t.approchees(), "arrondie") + ", "
                    + accord(t.fausses(), "fausse");
            if (l.enErreur() > 0) {
                texte += ", " + l.enErreur() + " sans réponse";
            }
            texte += " sur " + l.posees() + " questions" + (l.complet() ? "" : " (test pas fini : " + l.posees() + " sur "
                    + t.questions() + ")");
            return texte + " · " + ControleurComparaisonIA.prix(l.cout()) + " · température " + temperatures(l);
        }).collect(Collectors.joining("\n"));
    }

    /** « 0 fausse », « 1 fausse », « 2 fausses ». */
    private static String accord(int nombre, String mot) {
        return nombre + " " + mot + (nombre > 1 ? "s" : "");
    }

    private void afficherDetail(Ligne l) {
        if (l == null) {
            zoneDetail.clear();
            return;
        }
        QuestionFermee question = l.question().question();
        EchangeIA e = l.echange();
        StringBuilder texte = new StringBuilder(l.question().portefeuille() + " · " + question.libelle() + " : " + l.ia()
                + ", température " + temperature(e) + ", " + ControleurComparaisonIA.prix(l.prix()) + "\n\n");
        texte.append("Question posée : ").append(l.question().enonce()).append("\n");
        texte.append("Réponse de l'IA : ").append(reponse(l)).append("  →  ").append(verdict(l)).append("\n");
        texte.append("Bonne réponse : ").append(bonneReponse(l)).append("\n");
        String pourquoi = question.explication(l.question().fiche());
        if (pourquoi != null) {
            texte.append("Pourquoi : ").append(pourquoi).append("\n");
        }
        texte.append("Raisonnement de l'IA : ").append(e.reussi() ? e.reponse().demarche() : "pas de réponse (" + e.erreur() + ")");
        texte.append("\n\nPositions envoyées à l'IA :\n").append(l.question().fiche().lignes().stream()
                .map(ControleurAnalysteIA::ligneEnvoyee).collect(Collectors.joining("\n")));
        zoneDetail.setText(texte.toString());
        zoneDetail.positionCaret(0);
    }

    @FXML
    private void onLancer() {
        String nom = choixTest.getValue() == null ? "" : choixTest.getValue().strip();
        if (nom.isEmpty()) {
            avertir("Choisissez l'IA à tester.");
            return;
        }
        double plafond = ServiceComparaisonModeles.PLAFOND_PROPOSE;
        executeur.executer(() -> comparaison.estimer(List.of(nom), Integer.MAX_VALUE).get(0), estimation -> {
            if (estimation.aPoser() == 0) {
                avertir(nom + " a déjà répondu à toutes les questions : ses réponses sont affichées, rien à payer.");
                choixAffichage.setValue(nom);
                filtrer();
                return;
            }
            if (confirmer(nom, estimation, plafond)) {
                executeur.executerAvecProgression(avancement -> comparaison.lancer(List.of(nom), Integer.MAX_VALUE, plafond, avancement),
                        bilan -> {
                            choixAffichage.setValue(nom);
                            actualiser();
                            informer(bilan);
                        }, barreProgression, indicateurActivite);
            }
        }, indicateurActivite);
    }

    private boolean confirmer(String nom, EstimationCout estimation, double plafond) {
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION, estimation.aPoser() + " questions à poser à " + nom
                + ", pour environ " + ControleurComparaisonIA.prix(estimation.cout()) + ". Le test s'arrête de lui-même s'il atteint "
                + ControleurComparaisonIA.prix(plafond) + ".", ButtonType.OK, ButtonType.CANCEL);
        confirmation.setHeaderText("Lancer le test de " + nom + " ?");
        return confirmation.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    @FXML
    private void onExporter() {
        executeur.executer(() -> comparaison.exporter(DOSSIER_EXPORT), fichiers -> {
            Alert fait = new Alert(Alert.AlertType.INFORMATION, "Fichiers écrits : " + fichiers.stream()
                    .map(f -> f.toAbsolutePath().toString()).collect(Collectors.joining(", ")));
            fait.setHeaderText(null);
            fait.showAndWait();
        }, indicateurActivite);
    }

    // ------------------------------------------------------------------ textes

    private static String reponse(Ligne l) {
        if (!l.detail().repondue()) {
            return "pas de réponse";
        }
        return ControleurAnalysteIA.valeur(l.question().question(), l.question().fiche(), l.echange().verification().valeurIA());
    }

    private static String bonneReponse(Ligne l) {
        return ControleurAnalysteIA.valeur(l.question().question(), l.question().fiche(), l.reference());
    }

    private static String verdict(Ligne l) {
        return l.detail().repondue() ? ControleurAnalysteIA.libelleVerdict(l.detail().statut()) : "erreur";
    }

    /** « 0 » ; « 1 (imposée) » quand le modèle refuse 0 et garde la sienne ; « – » si elle n'a pas été notée. */
    static String temperature(EchangeIA e) {
        Double t = e == null || e.reponse() == null ? null : e.reponse().temperature();
        if (t == null) {
            return "–";
        }
        return t == 0 ? "0" : Affichage.nombre(t, 1) + " (imposée)";
    }

    /** Les températures des réponses d'une IA : « 0 », « 1 (imposée) », ou les deux. */
    private static String temperatures(ResultatComparaison.LigneModele l) {
        List<String> vues = l.resultat().details().stream().filter(ResultatBanc.Detail::repondue)
                .map(d -> temperature(d.echange())).distinct().toList();
        return vues.isEmpty() ? "–" : String.join(" et ", vues);
    }

    private void informer(LancementComparaison bilan) {
        StringBuilder texte = new StringBuilder(bilan.posees() + " questions posées, pour environ "
                + ControleurComparaisonIA.prix(bilan.depense()) + ".");
        bilan.remarques().forEach(r -> texte.append("\n").append(r));
        Alert fait = new Alert(Alert.AlertType.INFORMATION, texte.toString());
        fait.setHeaderText("Test terminé");
        fait.showAndWait();
    }

    private static void avertir(String message) {
        Alert alerte = new Alert(Alert.AlertType.WARNING, message);
        alerte.setHeaderText(null);
        alerte.showAndWait();
    }
}
