package fr.insa.energyrisk.controleur;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javafx.beans.NamedArg;
import javafx.scene.chart.Axis;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.shape.Line;

/**
 * Histogramme des pertes historiques, avec deux traits verticaux : la VaR historique et la VaR paramétrique.
 * L'axe des classes ne connaît que des libellés : la position d'un trait se déduit de celle des classes.
 */
public class HistogrammePertes extends BarChart<String, Number> {

    private static final int CLASSES_MAX = 30;
    private static final double LARGEUR_MIN_CLASSE = 0.02;

    private final Line traitHistorique = trait("trait-var-historique");
    private final Line traitParametrique = trait("trait-var-parametrique");
    private List<String> libelles = List.of();
    private double min;
    private double largeur;
    private double varHistorique;
    private double varParametrique;

    public HistogrammePertes(@NamedArg("xAxis") Axis<String> xAxis, @NamedArg("yAxis") Axis<Number> yAxis) {
        super(xAxis, yAxis);
        setAnimated(false);
        setLegendVisible(false);
        setBarGap(0);
        setCategoryGap(1);
    }

    private static Line trait(String classe) {
        Line trait = new Line();
        trait.getStyleClass().add(classe);
        trait.setManaged(false);
        trait.setVisible(false);
        return trait;
    }

    /**
     * Au plus 30 classes d'au moins 2 centimes : chaque barre garde son propre libellé au centime
     * (l'axe fusionne les libellés identiques, et la dernière de leurs barres écrase les autres).
     */
    static int nombreClasses(double etendue) {
        return (int) Math.max(1, Math.min(CLASSES_MAX, etendue / LARGEUR_MIN_CLASSE));
    }

    /**
     * Abscisse d'une perte, les classes étant centrées entre {@code premier} et {@code dernier} : le centre de la
     * classe c correspond à la perte min + (c + 0,5) x largeur.
     */
    static double abscisse(double perte, double min, double largeur, double premier, double dernier, int classes) {
        if (classes < 2 || largeur == 0) {
            return premier;
        }
        return premier + ((perte - min) / largeur - 0.5) * (dernier - premier) / (classes - 1);
    }

    /** Les classes couvrent les pertes et les deux VaR : les traits restent toujours dans le graphique. */
    void afficher(double[] pertes, double varHist, double varParam) {
        varHistorique = varHist;
        varParametrique = varParam;
        min = Math.min(Arrays.stream(pertes).min().orElse(0), Math.min(varHist, varParam));
        double max = Math.max(Arrays.stream(pertes).max().orElse(0), Math.max(varHist, varParam));
        int classes = nombreClasses(max - min);
        largeur = (max - min) / classes;
        int[] effectifs = new int[classes];
        for (double perte : pertes) {
            effectifs[largeur == 0 ? 0 : (int) Math.min(classes - 1, (perte - min) / largeur)]++;
        }
        List<String> noms = new ArrayList<>();
        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        for (int c = 0; c < classes; c++) {
            String nom = Affichage.dollars(min + (c + 0.5) * largeur);
            noms.add(nom);
            serie.getData().add(new XYChart.Data<>(nom, effectifs[c]));
        }
        libelles = noms;
        getData().setAll(List.of(serie));
        // Après les barres, qui viennent d'être ajoutées : les traits passent devant
        getPlotChildren().removeAll(traitHistorique, traitParametrique);
        getPlotChildren().addAll(traitHistorique, traitParametrique);
        requestChartLayout();
    }

    void vider() {
        libelles = List.of();
        getData().clear();
        traitHistorique.setVisible(false);
        traitParametrique.setVisible(false);
    }

    @Override
    protected void layoutPlotChildren() {
        super.layoutPlotChildren();
        placer(traitHistorique, varHistorique);
        placer(traitParametrique, varParametrique);
    }

    private void placer(Line trait, double perte) {
        trait.setVisible(!libelles.isEmpty());
        if (libelles.isEmpty()) {
            return;
        }
        double x = abscisse(perte, min, largeur, getXAxis().getDisplayPosition(libelles.get(0)),
                getXAxis().getDisplayPosition(libelles.get(libelles.size() - 1)), libelles.size());
        trait.setStartX(x);
        trait.setEndX(x);
        trait.setStartY(0);
        trait.setEndY(getYAxis().getHeight());
    }
}
