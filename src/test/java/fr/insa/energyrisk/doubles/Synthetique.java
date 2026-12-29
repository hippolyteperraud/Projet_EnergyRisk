package fr.insa.energyrisk.doubles;

import static fr.insa.energyrisk.doubles.Marche.CL;
import static fr.insa.energyrisk.doubles.Marche.DIESEL_NY;
import static fr.insa.energyrisk.doubles.Marche.HO;
import static fr.insa.energyrisk.doubles.Marche.KEROSENE;
import static fr.insa.energyrisk.doubles.Marche.WTI;

import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Variations synthétiques à solution connue : CL et HO indépendants (écart type 2 %) ;
 * WTI identique à CL ; KEROSENE = 0,5 CL + 0,8 HO exactement ; DIESEL_NY = HO + bruit.
 */
public final class Synthetique {

    public static final List<Instrument> INSTRUMENTS = List.of(WTI, KEROSENE, DIESEL_NY, CL, HO);

    private Synthetique() {
    }

    public static MatriceVariations variations(Frequence frequence, int n, long graine) {
        Random hasard = new Random(graine);
        List<LocalDate> dates = new ArrayList<>();
        double[][] valeurs = new double[n][];
        LocalDate date = LocalDate.of(2015, 1, 2);
        for (int t = 0; t < n; t++) {
            double cl = 0.02 * hasard.nextGaussian();
            double ho = 0.02 * hasard.nextGaussian();
            valeurs[t] = new double[] {cl, 0.5 * cl + 0.8 * ho, ho + 0.005 * hasard.nextGaussian(), cl, ho};
            dates.add(date);
            date = date.plusDays(frequence == Frequence.QUOTIDIENNE ? 1 : 7);
        }
        return new MatriceVariations(dates, INSTRUMENTS, valeurs, frequence);
    }

    /** Dépôt de marché en mémoire, avec 600 variations quotidiennes et 300 hebdomadaires. */
    public static DepotMarcheMemoire depot() {
        return Marche.depot().avecVariations(variations(Frequence.QUOTIDIENNE, 600, 1))
                .avecVariations(variations(Frequence.HEBDOMADAIRE, 300, 2));
    }
}
