package fr.insa.energyrisk.modele.domaine.crise;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.port.DepotMarche;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalDouble;

/**
 * Crise historique (D13) : les variations quotidiennes réelles de la période, cumulées depuis le
 * début, sont appliquées aux expositions actuelles, sans et avec couverture.
 */
public class CriseHistorique {

    /** Nombre minimal de variations quotidiennes communes pour rejouer une période. */
    public static final int OBSERVATIONS_MIN = 10;

    private final String nom;
    private final LocalDate debut;
    private final LocalDate fin;

    public CriseHistorique(String nom, LocalDate debut, LocalDate fin) {
        if (fin.isBefore(debut)) {
            throw new ExceptionMetier("PERIODE_INVALIDE", "La fin de la période précède son début.");
        }
        this.nom = nom;
        this.debut = debut;
        this.fin = fin;
    }

    /** Les quatre crises prédéfinies du document 3 ; leurs bornes sont modifiables à l'écran. */
    public static List<CriseHistorique> predefinies() {
        return List.of(
                new CriseHistorique("Krach de 2008", LocalDate.of(2008, 7, 3), LocalDate.of(2008, 12, 23)),
                new CriseHistorique("Chute du pétrole 2014-2016", LocalDate.of(2014, 6, 20), LocalDate.of(2016, 2, 11)),
                new CriseHistorique("Covid-19 (2020)", LocalDate.of(2020, 2, 20), LocalDate.of(2020, 4, 28)),
                new CriseHistorique("Guerre en Ukraine (2022)", LocalDate.of(2022, 2, 23), LocalDate.of(2022, 6, 30)));
    }

    public String getNom() {
        return nom;
    }

    public LocalDate getDebut() {
        return debut;
    }

    public LocalDate getFin() {
        return fin;
    }

    /**
     * @param physique   expositions physiques en dollars
     * @param couverture expositions de couverture en dollars (vides : pas de couverture)
     */
    public ResultatCrise evaluer(Expositions physique, Expositions couverture, DepotMarche marche) {
        Expositions total = physique.plus(couverture);
        List<Instrument> instruments = new ArrayList<>(new LinkedHashSet<>(total.instruments()));
        MatriceVariations m = marche.variations(instruments, Frequence.QUOTIDIENNE, debut, fin);
        int n = m.nombreObservations();
        if (n < OBSERVATIONS_MIN) {
            throw new ExceptionMetier("CRISE_COURTE", "Seulement " + n + " variations quotidiennes communes aux "
                    + "instruments sur la période (au moins " + OBSERVATIONS_MIN + ").");
        }
        double[] sans = physique.vecteur(instruments);
        double[] avec = total.vecteur(instruments);
        double[][] colonnes = instruments.stream().map(m::colonne).toArray(double[][]::new);
        double[] cumul = new double[instruments.size()];
        java.util.Arrays.fill(cumul, 1.0);

        List<PointValeur> trajectoireSans = new ArrayList<>();
        List<PointValeur> trajectoireAvec = new ArrayList<>();
        double perteMaxSans = 0;
        double perteMaxAvec = 0;
        double carresSans = 0;
        double carresAvec = 0;
        for (int t = 0; t < n; t++) {
            double valeurSans = 0;
            double valeurAvec = 0;
            double jourSans = 0;
            double jourAvec = 0;
            for (int j = 0; j < instruments.size(); j++) {
                double r = colonnes[j][t];
                jourSans += sans[j] * r;
                jourAvec += avec[j] * r;
                cumul[j] *= 1 + r;
                valeurSans += sans[j] * (cumul[j] - 1);
                valeurAvec += avec[j] * (cumul[j] - 1);
            }
            carresSans += jourSans * jourSans;
            carresAvec += jourAvec * jourAvec;
            trajectoireSans.add(new PointValeur(m.dates().get(t), valeurSans));
            trajectoireAvec.add(new PointValeur(m.dates().get(t), valeurAvec));
            perteMaxSans = Math.max(perteMaxSans, -valeurSans);
            perteMaxAvec = Math.max(perteMaxAvec, -valeurAvec);
        }
        List<PerteParPosition> pertes = new ArrayList<>();
        for (int j = 0; j < instruments.size(); j++) {
            pertes.add(new PerteParPosition(instruments.get(j), -avec[j] * (cumul[j] - 1)));
        }
        OptionalDouble efficacite = couverture.instruments().isEmpty() || carresSans == 0
                ? OptionalDouble.empty() : OptionalDouble.of(1 - carresAvec / carresSans);
        return new ResultatCrise(nom, -trajectoireSans.get(n - 1).valeur(), -trajectoireAvec.get(n - 1).valeur(),
                perteMaxSans, perteMaxAvec, efficacite, n, m.debut(), m.fin(), trajectoireSans, trajectoireAvec, pertes);
    }

    @Override
    public String toString() {
        return nom;
    }
}
