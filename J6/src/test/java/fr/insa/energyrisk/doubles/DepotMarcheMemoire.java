package fr.insa.energyrisk.doubles;

import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.marche.CatalogueInstruments;
import fr.insa.energyrisk.modele.domaine.marche.EtatSerie;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.port.DepotMarche;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Double en mémoire de DepotMarche : catalogue, prix et variations fournis par le test. */
public class DepotMarcheMemoire implements DepotMarche {

    private final CatalogueInstruments catalogue;
    private PrixCourants prix;
    private final Map<Frequence, MatriceVariations> variations = new EnumMap<>(Frequence.class);
    private final List<EtatSerie> etats = new ArrayList<>();

    public DepotMarcheMemoire(CatalogueInstruments catalogue, PrixCourants prix) {
        this.catalogue = catalogue;
        this.prix = prix;
    }

    /** Variations de tous les instruments, sur toutes les dates (une matrice par fréquence). */
    public DepotMarcheMemoire avecVariations(MatriceVariations toutes) {
        variations.put(toutes.frequence(), toutes);
        return this;
    }

    public void definirPrix(PrixCourants nouveaux) {
        prix = nouveaux;
    }

    public List<EtatSerie> etats() {
        return etats;
    }

    @Override
    public CatalogueInstruments catalogue() {
        return catalogue;
    }

    @Override
    public PrixCourants prixCourants() {
        return prix;
    }

    @Override
    public MatriceVariations variations(List<Instrument> instruments, Frequence frequence, int nombre) {
        MatriceVariations toutes = selection(instruments, frequence, LocalDate.MIN, LocalDate.MAX);
        int debut = Math.max(0, toutes.nombreObservations() - nombre);
        return selectionLignes(toutes, debut, toutes.nombreObservations());
    }

    @Override
    public MatriceVariations variations(List<Instrument> instruments, Frequence frequence,
                                        LocalDate debut, LocalDate fin) {
        return selection(instruments, frequence, debut, fin);
    }

    @Override
    public List<EtatSerie> etatSeries() {
        return List.copyOf(etats);
    }

    private MatriceVariations selection(List<Instrument> instruments, Frequence frequence, LocalDate debut,
                                        LocalDate fin) {
        MatriceVariations toutes = variations.get(frequence);
        if (toutes == null) {
            return new MatriceVariations(List.of(), instruments, new double[0][], frequence);
        }
        List<LocalDate> dates = new ArrayList<>();
        List<double[]> lignes = new ArrayList<>();
        double[][] colonnes = instruments.stream().map(toutes::colonne).toArray(double[][]::new);
        for (int t = 0; t < toutes.nombreObservations(); t++) {
            LocalDate date = toutes.dates().get(t);
            if (!date.isBefore(debut) && !date.isAfter(fin)) {
                double[] ligne = new double[instruments.size()];
                for (int j = 0; j < instruments.size(); j++) {
                    ligne[j] = colonnes[j][t];
                }
                dates.add(date);
                lignes.add(ligne);
            }
        }
        return new MatriceVariations(dates, instruments, lignes.toArray(new double[0][]), frequence);
    }

    private static MatriceVariations selectionLignes(MatriceVariations m, int debut, int fin) {
        double[][] colonnes = m.instruments().stream().map(m::colonne).toArray(double[][]::new);
        double[][] lignes = new double[fin - debut][m.instruments().size()];
        for (int t = debut; t < fin; t++) {
            for (int j = 0; j < colonnes.length; j++) {
                lignes[t - debut][j] = colonnes[j][t];
            }
        }
        return new MatriceVariations(m.dates().subList(debut, fin), m.instruments(), lignes, m.frequence());
    }
}
