package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CatalogueModelesIA;
import fr.insa.energyrisk.modele.domaine.ia.DiagnosticErreur;
import fr.insa.energyrisk.modele.domaine.ia.EstimationCout;
import fr.insa.energyrisk.modele.domaine.ia.LancementComparaison;
import fr.insa.energyrisk.modele.domaine.ia.ModeleIA;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.ia.ResultatComparaison;
import fr.insa.energyrisk.modele.service.ServiceComparaisonModeles;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.layout.HBox;

/**
 * Comparer les IA : trois onglets, en mots simples. Résultats (classement et phrase de conclusion), question par
 * question, et lancement d'un test au prix affiché d'avance. Les statistiques détaillées (intervalle de confiance,
 * test de McNemar, accord des IA) restent calculées : elles guident la conclusion et sont dans l'export CSV.
 * À l'ouverture, tout est relu dans la base : aucun appel à l'IA.
 */
public class ControleurComparaisonIA {

    private static final Path DOSSIER_EXPORT = Path.of("data", "comparaison_ia");

    private final ServiceComparaisonModeles comparaison;
    private final ExecuteurTaches executeur;
    /** IA cochées et IA ajoutées à la main : conservées d'un rafraîchissement à l'autre. */
    private final Set<String> coches = new LinkedHashSet<>();
    private final Set<String> ajoutes = new LinkedHashSet<>();
    private int questionsBanc = 45;
    private boolean premiereFois = true;

    @FXML
    private Label libelleSynthese;
    @FXML
    private TabPane onglets;
    @FXML
    private Tab ongletResultats;
    @FXML
    private Tab ongletLancer;
    @FXML
    private TableView<ResultatComparaison.LigneModele> tableClassement;
    @FXML
    private TableView<ResultatComparaison.LigneQuestion> tableQuestions;
    @FXML
    private TextArea zoneDemarches;
    @FXML
    private Label libelleLancer;
    @FXML
    private TableView<ChoixModele> tableModeles;
    @FXML
    private TextField champAutreModele;
    @FXML
    private Spinner<Integer> champQuestions;
    @FXML
    private TextField champPlafond;
    @FXML
    private Button boutonLancer;
    @FXML
    private Button boutonExporter;
    @FXML
    private ProgressBar barreProgression;
    @FXML
    private ProgressIndicator indicateurActivite;
    @FXML
    private Label libelleEstimation;

    public ControleurComparaisonIA(ServiceComparaisonModeles comparaison, ExecuteurTaches executeur) {
        this.comparaison = comparaison;
        this.executeur = executeur;
    }

    /** Une IA proposée : cochée ou non, et le prix de ce qu'il lui reste à faire. */
    private static final class ChoixModele {

        private final BooleanProperty coche = new SimpleBooleanProperty(false);
        private final EstimationCout estimation;

        ChoixModele(EstimationCout estimation, boolean choisi) {
            this.estimation = estimation;
            coche.set(choisi);
        }

        String nom() {
            return estimation.modele().nom();
        }
    }

    private record Presentation(BancEssai banc, CatalogueModelesIA catalogue, List<EstimationCout> estimations,
                                ResultatComparaison resultat) {
    }

    @FXML
    private void initialize() {
        tableClassement.getColumns().setAll(List.of(
                Affichage.colonneNombre("#", 35, l -> String.valueOf(tableClassement.getItems().indexOf(l) + 1)),
                Affichage.colonne("IA", 170, ResultatComparaison.LigneModele::nom),
                Affichage.colonneNombre("Bonnes réponses", 140, l -> l.resultat().total().justes() + " sur " + l.posees()),
                colonneReussite(),
                Affichage.colonneNombre("Coût du test", 110, l -> prix(l.cout())),
                Affichage.colonne("Erreur la plus fréquente", 290, ControleurComparaisonIA::erreurFrequente),
                Affichage.colonne("Test", 150, l -> l.complet() ? "complet" : "pas fini : " + l.posees() + " sur " + questionsBanc)));

        tableQuestions.getSelectionModel().selectedItemProperty().addListener((o, avant, q) -> afficherDemarches(q));

        TableColumn<ChoixModele, Boolean> coche = new TableColumn<>("Tester");
        coche.setPrefWidth(60);
        coche.setEditable(true);
        coche.setCellValueFactory(c -> c.getValue().coche);
        coche.setCellFactory(CheckBoxTableCell.forTableColumn(coche));
        tableModeles.getColumns().setAll(List.of(coche,
                Affichage.colonne("IA", 170, ChoixModele::nom),
                Affichage.colonneNombre("Déjà fait", 90, c -> (questionsBanc - c.estimation.restants()) + " / " + questionsBanc),
                Affichage.colonneNombre("Prix estimé", 100, c -> c.estimation.aPoser() == 0 ? "rien à payer" : prix(c.estimation.cout())),
                Affichage.colonne("Remarque", 420, c -> c.estimation.modele().note())));

        Affichage.champEntier(champQuestions, 1, 45, 45, 1);
        champQuestions.valueProperty().addListener((o, avant, apres) -> actualiser());
        champPlafond.setText(Affichage.decimales(ServiceComparaisonModeles.PLAFOND_PROPOSE, 2));
        champPlafond.textProperty().addListener((o, avant, apres) -> afficherEstimation());

        boutonLancer.disableProperty().bind(indicateurActivite.visibleProperty());
        boutonExporter.disableProperty().bind(indicateurActivite.visibleProperty());
        Affichage.rafraichirAuRetour(libelleSynthese, this::actualiser);     // toujours affiché, quel que soit l'onglet
        actualiser();
    }

    /** « Réussite » : une barre et un pourcentage, lisibles d'un coup d'œil. */
    private static TableColumn<ResultatComparaison.LigneModele, ResultatComparaison.LigneModele> colonneReussite() {
        TableColumn<ResultatComparaison.LigneModele, ResultatComparaison.LigneModele> colonne = new TableColumn<>("Réussite");
        colonne.setPrefWidth(190);
        colonne.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        colonne.setCellFactory(c -> new TableCell<>() {
            private final ProgressBar barre = new ProgressBar();
            private final Label texte = new Label();
            private final HBox boite = new HBox(8, barre, texte);

            {
                barre.setPrefWidth(110);
                texte.getStyleClass().add("texte-reussite");
                boite.setAlignment(Pos.CENTER_LEFT);
            }

            @Override
            protected void updateItem(ResultatComparaison.LigneModele l, boolean vide) {
                super.updateItem(l, vide);
                if (vide || l == null) {
                    setGraphic(null);
                    return;
                }
                double taux = Double.isFinite(l.tauxPosees()) ? l.tauxPosees() : 0;
                barre.setProgress(taux);
                texte.setText(Affichage.decimales(taux * 100, 0) + " %");
                setGraphic(boite);
            }
        });
        return colonne;
    }

    /** IA proposées, prix estimés et résultats enregistrés ; aucun appel à l'IA. Pas pendant un test. */
    private void actualiser() {
        if (indicateurActivite.isVisible()) {
            return;
        }
        int questions = questionsParModele();
        List<String> enPlus = List.copyOf(ajoutes);
        executeur.executer(() -> {
            List<String> noms = new ArrayList<>(comparaison.modelesProposes().stream().map(ModeleIA::nom).toList());
            enPlus.stream().filter(n -> !noms.contains(n)).forEach(noms::add);
            return new Presentation(comparaison.banc(), comparaison.catalogue(), comparaison.estimer(noms, questions),
                    comparaison.comparer());
        }, this::presenter, libelleSynthese::setText, null);
    }

    private void presenter(Presentation p) {
        questionsBanc = p.banc().questions().size();
        libelleLancer.setText("Cochez les IA à tester. Le prix s'affiche avant de lancer, et une question déjà faite par une IA "
                + "n'est jamais repayée. Prix d'OpenAI relevés le " + p.catalogue().tarifsDu() + ".");
        tableModeles.getItems().setAll(p.estimations().stream().map(e -> {
            ChoixModele choix = new ChoixModele(e, coches.contains(e.modele().nom()));
            choix.coche.addListener((o, avant, coche) -> {
                if (coche) {
                    coches.add(choix.nom());
                } else {
                    coches.remove(choix.nom());
                }
                afficherEstimation();
            });
            return choix;
        }).toList());
        afficherEstimation();
        afficher(p.resultat());
        if (premiereFois) {
            premiereFois = false;
            onglets.getSelectionModel().select(p.resultat().vide() ? ongletLancer : ongletResultats);
        }
    }

    private void afficherEstimation() {
        List<ChoixModele> choisis = choisis();
        if (choisis.isEmpty()) {
            libelleEstimation.setText("Cochez au moins une IA : le prix s'affiche ici.");
            return;
        }
        int questions = choisis.stream().mapToInt(c -> c.estimation.aPoser()).sum();
        double cout = choisis.stream().mapToDouble(c -> c.estimation.cout()).sum();
        double plafond = Affichage.lireNombre(champPlafond.getText());
        String texte = choisis.size() + " IA, " + questions + " questions : environ " + prix(cout) + ".";
        if (plafond > 0 && cout > plafond) {
            texte += " Le test s'arrêtera à " + prix(plafond) + ".";
        }
        libelleEstimation.setText(texte);
    }

    @FXML
    private void onAjouterModele() {
        String nom = champAutreModele.getText() == null ? "" : champAutreModele.getText().strip();
        if (nom.isEmpty()) {
            return;
        }
        ajoutes.add(nom);
        coches.add(nom);
        champAutreModele.clear();
        actualiser();
    }

    @FXML
    private void onLancer() {
        List<ChoixModele> choisis = choisis();
        if (choisis.isEmpty()) {
            avertir("Cochez au moins une IA à tester.");
            return;
        }
        double plafond = Affichage.lireNombre(champPlafond.getText());
        if (!(plafond > 0)) {
            avertir("La dépense maximum doit être un montant positif, en dollars (par exemple 0,50).");
            return;
        }
        if (choisis.stream().allMatch(c -> c.estimation.aPoser() == 0)) {
            avertir("Rien à payer : ces IA ont déjà fait tout le test. Leurs résultats sont dans « Résultats ».");
            return;
        }
        double total = choisis.stream().mapToDouble(c -> c.estimation.cout()).sum();
        String detail = choisis.stream().filter(c -> c.estimation.aPoser() > 0).map(c -> "• " + c.nom() + " : "
                + c.estimation.aPoser() + " questions, environ " + prix(c.estimation.cout())).collect(Collectors.joining("\n"));
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION, detail + "\n\nPrix estimé : " + prix(total)
                + ". Le test s'arrête de lui-même s'il atteint " + prix(plafond) + ".", ButtonType.OK, ButtonType.CANCEL);
        confirmation.setHeaderText("Lancer le test ?");
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        List<String> noms = choisis.stream().map(ChoixModele::nom).toList();
        int questions = questionsParModele();
        executeur.executerAvecProgression(avancement -> comparaison.lancer(noms, questions, plafond, avancement), bilan -> {
            afficher(bilan.resultat());
            onglets.getSelectionModel().select(ongletResultats);
            actualiser();
            informer(bilan);
        }, barreProgression, indicateurActivite);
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

    // ------------------------------------------------------------------ résultats

    private void afficher(ResultatComparaison r) {
        tableClassement.getItems().setAll(r.classement());
        afficherQuestions(r);
        libelleSynthese.setText(synthese(r));
    }

    /** La question, sa bonne réponse, puis une colonne par IA, dans l'ordre du classement. */
    private void afficherQuestions(ResultatComparaison r) {
        int choisie = tableQuestions.getSelectionModel().getSelectedIndex();
        List<TableColumn<ResultatComparaison.LigneQuestion, String>> colonnes = new ArrayList<>(List.of(
                Affichage.colonne("Port.", 50, q -> q.question().portefeuille()),
                Affichage.colonne("Question", 220, q -> q.question().question().libelle()),
                Affichage.colonneNombre("Bonne réponse", 150, q -> ControleurAnalysteIA.valeur(q.question().question(),
                        q.question().fiche(), q.reference()))));
        for (ResultatComparaison.LigneModele l : r.classement()) {
            colonnes.add(colonneModele(l.nom(), q -> q.parModele().get(l.nom())));
        }
        tableQuestions.getColumns().setAll(colonnes);
        tableQuestions.getItems().setAll(r.questions());
        if (choisie >= 0 && choisie < r.questions().size()) {
            tableQuestions.getSelectionModel().select(choisie);
        }
    }

    private static TableColumn<ResultatComparaison.LigneQuestion, String> colonneModele(
            String nom, Function<ResultatComparaison.LigneQuestion, ResultatBanc.Detail> detail) {
        TableColumn<ResultatComparaison.LigneQuestion, String> colonne = Affichage.colonne(nom, 170, q -> {
            ResultatBanc.Detail d = detail.apply(q);
            if (d == null || d.echange() == null) {
                return "pas encore posée";
            }
            return d.repondue() ? ControleurAnalysteIA.valeur(q.question().question(), q.question().fiche(),
                    d.echange().verification().valeurIA()) + " · " + ControleurAnalysteIA.libelleVerdict(d.statut()) : "pas de réponse";
        });
        colonne.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String valeur, boolean vide) {
                super.updateItem(valeur, vide);
                setText(vide ? null : valeur);
                getStyleClass().removeAll("verdict-juste", "verdict-approche", "verdict-faux");
                ResultatComparaison.LigneQuestion q = vide ? null : getTableRow().getItem();
                ResultatBanc.Detail d = q == null ? null : detail.apply(q);
                if (d != null && d.repondue()) {
                    getStyleClass().add(ControleurAnalysteIA.styleVerdict(d.statut()));
                }
            }
        });
        return colonne;
    }

    private void afficherDemarches(ResultatComparaison.LigneQuestion q) {
        if (q == null) {
            zoneDemarches.clear();
            return;
        }
        StringBuilder texte = new StringBuilder(q.question().enonce() + "\nBonne réponse : "
                + ControleurAnalysteIA.valeur(q.question().question(), q.question().fiche(), q.reference()) + "\n");
        q.parModele().forEach((nom, d) -> {
            texte.append("\n").append(nom).append(" : ");
            if (d.echange() == null) {
                texte.append("pas encore posée.");
            } else if (!d.repondue()) {
                texte.append("pas de réponse (").append(d.echange().erreur()).append(").");
            } else {
                texte.append(ControleurAnalysteIA.valeur(q.question().question(), q.question().fiche(),
                                d.echange().verification().valeurIA()))
                        .append(", ").append(ControleurAnalysteIA.libelleVerdict(d.statut()));
                if (d.diagnostic() != null) {
                    texte.append(" (").append(d.diagnostic().libelle().toLowerCase(Locale.FRENCH)).append(")");
                }
                texte.append(". Son raisonnement : ").append(d.echange().reponse().demarche());
            }
        });
        zoneDemarches.setText(texte.toString());
    }

    /**
     * La conclusion, en mots simples : la meilleure IA, si la suivante fait vraiment moins bien (test de McNemar), la
     * moins chère qui fait aussi bien, et les tests pas finis (intervalle de confiance plus large).
     */
    static String synthese(ResultatComparaison r) {
        if (r.vide()) {
            return "Aucune IA n'a encore passé le test.\nOnglet « Lancer un test » : cochez des IA ; le prix s'affiche avant de lancer.";
        }
        List<ResultatComparaison.LigneModele> classement = r.classement();
        ResultatComparaison.LigneModele tete = classement.get(0);
        List<String> lignes = new ArrayList<>();
        lignes.add("Meilleure IA : " + tete.nom() + ", " + tete.resultat().total().justes() + " bonnes réponses sur " + tete.posees()
                + " (" + Affichage.decimales(tete.tauxPosees() * 100, 0) + " %), pour " + prix(tete.cout()) + ".");
        if (classement.size() >= 2) {
            ResultatComparaison.LigneModele deuxieme = classement.get(1);
            lignes.add(r.paires().get(0).significative()
                    ? "Elle fait nettement mieux que " + deuxieme.nom() + " (" + score(deuxieme) + ")."
                    : deuxieme.nom() + " fait presque aussi bien (" + score(deuxieme) + ") : trop peu de questions pour les départager.");
            ResultatComparaison.LigneModele economique = tete;
            for (int i = 1; i < classement.size(); i++) {
                ResultatComparaison.LigneModele l = classement.get(i);
                if (!r.paires().get(i - 1).significative() && l.coutMilleQuestions() < economique.coutMilleQuestions()) {
                    economique = l;
                }
            }
            if (economique != tete) {
                double rapport = tete.coutMilleQuestions() / economique.coutMilleQuestions();
                lignes.add("Meilleur rapport qualité-prix : " + economique.nom() + ", presque aussi juste (" + score(economique) + ")"
                        + (rapport >= 1.5 ? " et " + Math.round(rapport) + " fois moins chère." : " et moins chère."));
            }
        }
        String partiels = classement.stream().filter(l -> !l.complet()).map(ResultatComparaison.LigneModele::nom)
                .collect(Collectors.joining(", "));
        if (!partiels.isEmpty()) {
            lignes.add("Test pas fini pour " + partiels + " : résultat moins sûr.");
        }
        return String.join("\n", lignes);
    }

    /** « 40 sur 45 » : bonnes réponses sur questions posées. */
    private static String score(ResultatComparaison.LigneModele l) {
        return l.resultat().total().justes() + " sur " + l.posees();
    }

    /** La faute la plus fréquente parmi les réponses qui ne sont pas justes, ou l'absence de réponse. */
    static String erreurFrequente(ResultatComparaison.LigneModele l) {
        Map.Entry<DiagnosticErreur.Type, Integer> pire = l.erreurs().entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .max(Comparator.comparingInt((Map.Entry<DiagnosticErreur.Type, Integer> e) -> e.getValue())
                        .thenComparing(e -> -e.getKey().ordinal()))
                .orElse(null);
        if (l.enErreur() > 0 && (pire == null || l.enErreur() > pire.getValue())) {
            return "Pas de réponse (" + fois(l.enErreur()) + ")";
        }
        return pire == null ? "aucune" : pire.getKey().libelle() + " (" + fois(pire.getValue()) + ")";
    }

    private static String fois(int n) {
        return n + " fois";
    }

    // ------------------------------------------------------------------ outils

    private List<ChoixModele> choisis() {
        return tableModeles.getItems().stream().filter(c -> c.coche.get()).toList();
    }

    private int questionsParModele() {
        Integer valeur = champQuestions.getValue();
        return valeur == null ? 45 : valeur;
    }

    /** Un prix d'IA : au centime, ou au dix-millième de dollar en dessous d'un centime (« 0,0006 $ »). */
    static String prix(double montant) {
        if (!Double.isFinite(montant)) {
            return "–";
        }
        return montant != 0 && Math.abs(montant) < 0.01 ? Affichage.nombre(montant, 4) + " $" : Affichage.decimales(montant, 2) + " $";
    }

    private void informer(LancementComparaison bilan) {
        StringBuilder texte = new StringBuilder(bilan.posees() + " questions posées, pour environ " + prix(bilan.depense()) + ".");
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
