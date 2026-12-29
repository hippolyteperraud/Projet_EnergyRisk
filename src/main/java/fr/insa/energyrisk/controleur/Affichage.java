package fr.insa.energyrisk.controleur;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.util.StringConverter;

/** Formats français et colonnes de tableaux, communs aux contrôleurs. */
final class Affichage {

    private static final Locale FRANCAIS = Locale.FRANCE;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private Affichage() {
    }

    /** Montant en dollars, au centime (« 60,15 $ ») ; « – » s'il est inconnu. */
    static String dollars(double montant) {
        return Double.isFinite(montant) ? decimales(montant, 2) + " $" : "–";
    }

    static String nombre(double valeur, int decimalesMax) {
        if (!Double.isFinite(valeur)) {
            return "–";
        }
        NumberFormat format = NumberFormat.getNumberInstance(FRANCAIS);
        format.setMaximumFractionDigits(decimalesMax);
        return format.format(valeur);
    }

    /** Nombre à {@code decimales} décimales exactement, jamais « -0,00 » ; « – » s'il est inconnu. */
    static String decimales(double valeur, int decimales) {
        if (!Double.isFinite(valeur)) {
            return "–";
        }
        NumberFormat format = NumberFormat.getNumberInstance(FRANCAIS);
        format.setMinimumFractionDigits(decimales);
        format.setMaximumFractionDigits(decimales);
        return format.format(BigDecimal.valueOf(valeur).setScale(decimales, RoundingMode.HALF_UP));
    }

    /** Prix unitaire : au moins le centime, et ses décimales suivantes s'il en a (« 103,37 », « 1,203 »). */
    static String prix(double valeur) {
        if (!Double.isFinite(valeur)) {
            return "–";
        }
        NumberFormat format = NumberFormat.getNumberInstance(FRANCAIS);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(4);
        return format.format(valeur);
    }

    /** Pourcentage à deux décimales (0,86341 -> « 86,34 % ») ; « – » s'il est inconnu. */
    static String pourcentage(double part) {
        return Double.isFinite(part) ? decimales(part * 100, 2) + " %" : "–";
    }

    /** Efficacité d'une couverture ; négative, elle aggrave le risque : on le dit, car le pourcentage seul est illisible. */
    static String efficacite(double part) {
        if (!(part < 0)) {
            return pourcentage(part);
        }
        return pourcentage(part) + " (risque aggravé, écart type × " + decimales(Math.sqrt(1 - part), 2) + ")";
    }

    /**
     * Champ entier borné. Une saisie illisible ou vide est ignorée et le champ reprend sa dernière valeur :
     * le convertisseur par défaut lève une exception sur des lettres et vide la valeur sur un texte vide.
     */
    static void champEntier(Spinner<Integer> champ, int min, int max, int valeur, int pas) {
        IntegerSpinnerValueFactory fabrique = new IntegerSpinnerValueFactory(min, max, valeur, pas);
        fabrique.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer entier) {
                return entier == null ? "" : entier.toString();
            }

            @Override
            public Integer fromString(String texte) {
                return entierBorne(texte, min, max, fabrique.getValue());
            }
        });
        champ.setValueFactory(fabrique);
        champ.focusedProperty().addListener((o, etait, actif) -> {
            if (!actif) {
                champ.cancelEdit();   // réécrit dans le champ la valeur retenue
            }
        });
    }

    /** Valeur retenue pour une saisie : ramenée entre les bornes ; {@code defaut} si elle est illisible. */
    static int entierBorne(String texte, int min, int max, int defaut) {
        double lu = lireNombre(texte);
        return Double.isNaN(lu) ? defaut : (int) Math.max(min, Math.min(max, lu));
    }

    /** Nombre avec un point décimal, pour les feuilles de style (rgba). */
    static String nombreAnglais(double valeur) {
        return String.format(Locale.ROOT, "%.3f", valeur);
    }

    /**
     * Relance {@code action} chaque fois que la fenêtre contenant {@code noeud} redevient active :
     * les autres fenêtres modifient positions, prix et paramètres. {@code action} n'ouvre jamais d'alerte
     * (voir {@link ExecuteurTaches}) : en se fermant, celle-ci rendrait le focus et relancerait l'action.
     */
    static void rafraichirAuRetour(Node noeud, Runnable action) {
        noeud.sceneProperty().addListener((o, ancienne, scene) -> {
            if (scene != null) {
                scene.windowProperty().addListener((o2, avant, fenetre) -> {
                    if (fenetre != null) {
                        fenetre.focusedProperty().addListener((o3, etait, active) -> {
                            if (active) {
                                action.run();
                            }
                        });
                    }
                });
            }
        });
    }

    static String date(LocalDate date) {
        return date == null ? "–" : DATE.format(date);
    }

    static String dateHeure(LocalDateTime date) {
        return date == null ? "–" : DATE_HEURE.format(date);
    }

    /** Lit un nombre écrit à la française (virgule ou point, espaces ignorés) ; NaN s'il est illisible. */
    static double lireNombre(String texte) {
        String nettoye = texte == null ? "" : texte.strip().replaceAll("[\s\u00a0\u202f]", "")
                .replace('.', ',');
        if (nettoye.isEmpty()) {
            return Double.NaN;
        }
        ParsePosition position = new ParsePosition(0);
        Number valeur = NumberFormat.getNumberInstance(FRANCAIS).parse(nettoye, position);
        return valeur == null || position.getIndex() != nettoye.length() ? Double.NaN : valeur.doubleValue();
    }

    /** Colonne de texte calculée à partir de la ligne. */
    static <T> TableColumn<T, String> colonne(String titre, double largeur, Function<T, String> texte) {
        TableColumn<T, String> colonne = new TableColumn<>(titre);
        colonne.setPrefWidth(largeur);
        colonne.setCellValueFactory(cellule -> new ReadOnlyObjectWrapper<>(texte.apply(cellule.getValue())));
        return colonne;
    }

    /** Colonne de nombres, alignée à droite. */
    static <T> TableColumn<T, String> colonneNombre(String titre, double largeur, Function<T, String> texte) {
        TableColumn<T, String> colonne = colonne(titre, largeur, texte);
        colonne.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String valeur, boolean vide) {
                super.updateItem(valeur, vide);
                setText(vide ? null : valeur);
                setAlignment(Pos.CENTER_RIGHT);
            }
        });
        return colonne;
    }
}
