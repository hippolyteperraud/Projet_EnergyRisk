package fr.insa.energyrisk.controleur;

import fr.insa.energyrisk.modele.domaine.ia.ConsommationIA;
import fr.insa.energyrisk.modele.domaine.ia.DiagnosticErreur;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.LigneFiche;
import fr.insa.energyrisk.modele.domaine.ia.ModeleIA;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.StatutVerification;
import fr.insa.energyrisk.modele.service.ServiceAnalysteIA;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.text.Text;

/**
 * UC6 : questions fermées à l'IA sur les positions. Chaque réponse est un nombre, comparé à la bonne réponse calculée
 * par l'application : on voit tout de suite si l'IA a juste ou non.
 */
public class ControleurAnalysteIA {

    private static final String SANS_OBJET = "sans objet";

    private final ServiceAnalysteIA analyste;
    private final ExecuteurTaches executeur;

    @FXML
    private TableView<Ligne> tableQuestions;
    @FXML
    private Button boutonPoser;
    @FXML
    private Button boutonPoserToutes;
    @FXML
    private ProgressBar barreProgression;
    @FXML
    private ProgressIndicator indicateurActivite;
    @FXML
    private Label libelleBilan;
    @FXML
    private TextArea zoneDemarche;
    @FXML
    private TextArea zoneEnvoi;
    @FXML
    private Label libelleConsommation;
    @FXML
    private ComboBox<String> choixModele;
    @FXML
    private Label libelleModele;
    /** Modèle affiché : un choix dans la liste qui lui est égal n'est pas un changement. */
    private String modeleAffiche;
    private Map<QuestionFermee, Map<String, EchangeIA>> autresModeles = Map.of();

    public ControleurAnalysteIA(ServiceAnalysteIA analyste, ExecuteurTaches executeur) {
        this.analyste = analyste;
        this.executeur = executeur;
    }

    /** Une ligne du tableau : la question, si elle a un objet sur ces positions, et sa dernière réponse. */
    private record Ligne(QuestionFermee question, String enonce, boolean applicable, EchangeIA echange) {

        boolean reussie() {
            return echange != null && echange.reussi();
        }
    }

    private record Presentation(FichePositions fiche, Map<QuestionFermee, EchangeIA> reponses, ConsommationIA consommation,
                                Map<QuestionFermee, Map<String, EchangeIA>> autres) {
    }

    /** Le modèle qui répond et ceux du catalogue : affichés même sans position. */
    private record ChoixModeles(ModeleIA modele, List<String> noms) {
    }

    @FXML
    private void initialize() {
        TableColumn<Ligne, String> question = Affichage.colonne("Question", 500, Ligne::enonce);
        question.setCellFactory(c -> new TableCell<>() {
            private final Text texte = new Text();

            {
                texte.getStyleClass().add("texte-question");
                texte.wrappingWidthProperty().bind(c.widthProperty().subtract(14));
            }

            @Override
            protected void updateItem(String valeur, boolean vide) {
                super.updateItem(valeur, vide);
                texte.setText(vide ? null : valeur);
                setGraphic(vide ? null : texte);
            }
        });
        TableColumn<Ligne, String> verdict = Affichage.colonne("Verdict", 90, ControleurAnalysteIA::verdict);
        verdict.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String valeur, boolean vide) {
                super.updateItem(valeur, vide);
                setText(vide ? null : valeur);
                setAlignment(Pos.CENTER_LEFT);
                getStyleClass().removeAll("verdict-juste", "verdict-approche", "verdict-faux");
                Ligne ligne = vide ? null : getTableRow().getItem();
                if (ligne != null && ligne.reussie()) {
                    getStyleClass().add(styleVerdict(ligne.echange().verification().statut()));
                }
            }
        });
        tableQuestions.getColumns().setAll(List.of(question,
                Affichage.colonneNombre("Réponse de l'IA", 140, l -> l.reussie()
                        ? valeur(l.question(), l.echange().verification().valeurIA()) : "–"),
                Affichage.colonneNombre("Bonne réponse", 140, l -> l.reussie()
                        ? valeur(l.question(), l.echange().verification().reference()) : "–"),
                Affichage.colonneNombre("Écart", 120, l -> l.reussie()
                        ? valeur(l.question(), l.echange().verification().ecart()) : "–"),
                verdict));
        tableQuestions.getSelectionModel().selectedItemProperty().addListener((o, avant, ligne) -> afficherDemarche(ligne));
        boutonPoser.disableProperty().bind(indicateurActivite.visibleProperty()
                .or(tableQuestions.getSelectionModel().selectedItemProperty().isNull()));
        boutonPoserToutes.disableProperty().bind(indicateurActivite.visibleProperty()
                .or(Bindings.isEmpty(tableQuestions.getItems())));
        choixModele.setOnAction(e -> changerModele(choixModele.getValue()));
        Affichage.rafraichirAuRetour(tableQuestions, this::actualiser);
        actualiser();
    }

    /** Un autre modèle répond désormais (paramètres) ; ses réponses déjà obtenues sur ces positions s'affichent. */
    private void changerModele(String nom) {
        if (nom == null || nom.isBlank() || nom.strip().equals(modeleAffiche) || indicateurActivite.isVisible()) {
            return;
        }
        executeur.executer(() -> analyste.changerModele(nom), m -> actualiser(), indicateurActivite);
    }

    /** Positions actuelles et réponses déjà obtenues sur ces positions, sans appel à l'IA. */
    private void actualiser() {
        if (!indicateurActivite.isVisible()) {
            executeur.executer(() -> new ChoixModeles(analyste.modeleActif(),
                    analyste.catalogue().modeles().stream().map(ModeleIA::nom).toList()), this::presenterModele, libelleModele::setText, null);
            executeur.executer(() -> {
                FichePositions fiche = analyste.fiche();
                return new Presentation(fiche, analyste.reponsesConservees(fiche), analyste.consommation(),
                        analyste.reponsesDesAutresModeles(fiche));
            }, this::presenter, this::afficherErreur, null);
        }
    }

    private void afficherErreur(String message) {
        libelleBilan.setText(message);
        zoneEnvoi.clear();
        tableQuestions.getItems().clear();
    }

    private void presenter(Presentation p) {
        autresModeles = p.autres();
        int choisie = tableQuestions.getSelectionModel().getSelectedIndex();
        List<Ligne> lignes = QuestionFermee.valeurs(QuestionFermee.Famille.CALCUL).stream().map(q -> {
            boolean applicable = q.applicable(p.fiche());
            return new Ligne(q, applicable ? q.enonce(p.fiche()) : q.libelle(), applicable, p.reponses().get(q));
        }).toList();
        tableQuestions.getItems().setAll(lignes);
        tableQuestions.getSelectionModel().select(choisie >= 0 ? choisie : 0);
        zoneEnvoi.setText(p.fiche().lignes().stream().map(ControleurAnalysteIA::ligneEnvoyee).collect(Collectors.joining("\n")));
        libelleBilan.setText(bilan(lignes));
        libelleConsommation.setText("Consommation de l'IA depuis l'installation : " + p.consommation().echanges() + " échanges, "
                + Affichage.nombre(p.consommation().jetons(), 0) + " jetons, environ "
                + Affichage.nombre(p.consommation().cout(), 3) + " $, chaque modèle à ses tarifs (objectif : moins de 5 $).");
        afficherDemarche(tableQuestions.getSelectionModel().getSelectedItem());
    }

    private void presenterModele(ChoixModeles p) {
        modeleAffiche = p.modele().nom();
        List<String> noms = new ArrayList<>(p.noms());
        if (!noms.contains(modeleAffiche)) {
            noms.add(0, modeleAffiche);
        }
        if (!choixModele.getItems().equals(noms)) {
            choixModele.getItems().setAll(noms);
        }
        if (!modeleAffiche.equals(choixModele.getValue())) {
            choixModele.setValue(modeleAffiche);
        }
        ModeleIA m = p.modele();
        libelleModele.setText("Prix : " + Affichage.decimales(m.prixEntree(), 2) + " $ / " + Affichage.decimales(m.prixSortie(), 2)
                + " $ par million de jetons" + (m.note().isEmpty() ? "" : " (" + m.note() + ")") + ".");
    }

    @FXML
    private void onPoser() {
        Ligne ligne = tableQuestions.getSelectionModel().getSelectedItem();
        if (ligne == null || !ligne.applicable()) {
            libelleBilan.setText("Cette question n'a pas d'objet sur vos positions.");
            return;
        }
        executeur.executer(() -> analyste.poser(ligne.question()), echange -> actualiser(), indicateurActivite);
    }

    @FXML
    private void onPoserToutes() {
        // Une erreur bloquante interrompt la série : son alerte refermée, le retour sur la fenêtre réaffiche ce qui a été répondu
        executeur.executerAvecProgression(analyste::poserToutes, echanges -> actualiser(), barreProgression, indicateurActivite);
    }

    private void afficherDemarche(Ligne ligne) {
        if (ligne == null || ligne.echange() == null) {
            zoneDemarche.setText(ligne != null && !ligne.applicable() ? "Cette question n'a pas d'objet sur vos positions."
                    : ligne == null ? "" : autresReponses(ligne).strip());
        } else if (ligne.reussie()) {
            zoneDemarche.setText(ligne.echange().reponse().demarche() + autresReponses(ligne));
        } else {
            zoneDemarche.setText("Pas de réponse : " + ligne.echange().erreur() + autresReponses(ligne));
        }
    }

    /** Réponses déjà obtenues d'autres modèles sur ces positions : de quoi comparer sans rien redemander. */
    private String autresReponses(Ligne ligne) {
        Map<String, EchangeIA> autres = autresModeles.getOrDefault(ligne.question(), Map.of());
        if (autres.isEmpty()) {
            return "";
        }
        StringBuilder texte = new StringBuilder("\n\nLes autres IA, sur ces mêmes positions :");
        autres.forEach((nom, e) -> {
            texte.append("\n• ").append(nom).append(" : ").append(valeur(ligne.question(), e.verification().valeurIA()))
                    .append(", ").append(libelleVerdict(e.verification().statut()));
            DiagnosticErreur diagnostic = DiagnosticErreur.diagnostiquer(ligne.question(), e.fiche(), e.verification());
            if (diagnostic != null) {
                texte.append(" (").append(diagnostic.libelle()).append(")");
            }
        });
        return texte.toString();
    }

    private static String bilan(List<Ligne> lignes) {
        long posees = lignes.stream().filter(Ligne::reussie).count();
        if (posees == 0) {
            return "Choisissez une question, puis posez-la. L'IA répond par un nombre, et l'application dit s'il est juste.";
        }
        return posees + " réponse(s) : " + compte(lignes, StatutVerification.JUSTE) + " juste(s), "
                + compte(lignes, StatutVerification.APPROCHE) + " arrondie(s), " + compte(lignes, StatutVerification.FAUX) + " fausse(s).";
    }

    private static long compte(List<Ligne> lignes, StatutVerification statut) {
        return lignes.stream().filter(l -> l.reussie() && l.echange().verification().statut() == statut).count();
    }

    private static String verdict(Ligne l) {
        if (!l.applicable()) {
            return SANS_OBJET;
        }
        if (l.echange() == null) {
            return "–";
        }
        return l.reussie() ? libelleVerdict(l.echange().verification().statut()) : "erreur";
    }

    static String libelleVerdict(StatutVerification statut) {
        return switch (statut) {
            case JUSTE -> "juste";
            case APPROCHE -> "arrondi";
            case FAUX -> "faux";
        };
    }

    static String styleVerdict(StatutVerification statut) {
        return switch (statut) {
            case JUSTE -> "verdict-juste";
            case APPROCHE -> "verdict-approche";
            case FAUX -> "verdict-faux";
        };
    }

    /** « WTI, physique : -56 198 baril x 1, à 102,54 $ ». */
    static String ligneEnvoyee(LigneFiche l) {
        return l.instrument() + ", " + (l.contrat() ? "contrat" : "physique") + " : " + Affichage.nombre(l.quantite(), 6)
                + (l.contrat() ? " contrat(s) de " + Affichage.nombre(l.taille(), 0) + " " + l.unite() + "s" : " " + l.unite())
                + ", à " + Affichage.prix(l.prix()) + " $";
    }

    /** Montant au centime, part en pourcentage, nombre de contrats (une valeur non entière de l'IA reste visible). */
    static String valeur(QuestionFermee question, double valeur) {
        return switch (question.unite()) {
            case DOLLARS -> Affichage.dollars(valeur);
            case FRACTION -> Affichage.pourcentage(valeur);
            case CONTRATS -> Affichage.nombre(valeur, 2) + " contrats";
            case CHOIX -> "choix " + Affichage.nombre(valeur, 2);
        };
    }

    /** Comme {@link #valeur(QuestionFermee, double)}, et pour un choix, son libellé : « 2) vendre des contrats ». */
    static String valeur(QuestionFermee question, FichePositions fiche, double valeur) {
        return question.unite() == QuestionFermee.Unite.CHOIX ? question.libelleChoix(fiche, valeur) : valeur(question, valeur);
    }
}
