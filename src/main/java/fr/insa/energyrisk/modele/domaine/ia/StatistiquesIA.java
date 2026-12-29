package fr.insa.energyrisk.modele.domaine.ia;

/**
 * Ce que valent des scores sur 45 questions : 40 justes contre 38, est-ce vraiment mieux ? Intervalle de confiance
 * d'un taux (Wilson) et test exact de McNemar entre deux modèles passés sur les mêmes questions.
 */
public final class StatistiquesIA {

    /** Quantile de la loi normale pour un intervalle à 95 %. */
    public static final double Z_95 = 1.959963984540054;
    /** Seuil de la p-valeur sous lequel un écart entre deux modèles est dit significatif. */
    public static final double SEUIL = 0.05;

    private StatistiquesIA() {
    }

    /**
     * Intervalle de Wilson à 95 % du taux {@code succes / n} : {bas, haut}. Il reste juste près de 0 % et de 100 %,
     * là où l'intervalle usuel (p ± 1,96 σ) sortirait de [0, 1].
     */
    public static double[] wilson(int succes, int n) {
        if (n == 0) {
            return new double[] {0, 1};
        }
        double p = (double) succes / n;
        double z2 = Z_95 * Z_95;
        double centre = (p + z2 / (2.0 * n)) / (1 + z2 / n);
        double demiLargeur = Z_95 * Math.sqrt(p * (1 - p) / n + z2 / (4.0 * n * n)) / (1 + z2 / n);
        return new double[] {Math.max(0, centre - demiLargeur), Math.min(1, centre + demiLargeur)};
    }

    /**
     * Test exact de McNemar, bilatéral : {@code seulA} questions justes pour A seulement, {@code seulB} pour B
     * seulement (les questions où les deux ont juste, ou faux, ne départagent rien). Sous l'hypothèse « aussi bons »,
     * chaque désaccord penche d'un côté ou de l'autre avec une chance sur deux : p = 2 P(X ≤ min), X ~ B(seulA + seulB, 1/2).
     */
    public static double mcNemar(int seulA, int seulB) {
        int n = seulA + seulB;
        if (n == 0) {
            return 1;
        }
        int k = Math.min(seulA, seulB);
        double cumul = 0;
        double terme = Math.pow(0.5, n);   // C(n, 0) / 2^n
        for (int i = 0; i <= k; i++) {
            cumul += terme;
            terme = terme * (n - i) / (i + 1);
        }
        return Math.min(1, 2 * cumul);
    }
}
