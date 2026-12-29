package fr.insa.energyrisk.modele.domaine.ia;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.IntStream;

/**
 * Les seules questions qu'on peut poser à l'IA. Chacune appelle un seul nombre, calculable à partir des seules
 * positions, et l'application en connaît la bonne réponse : on sait donc toujours si l'IA a juste ou non.
 * Deux familles : le calcul (l'analyste et le premier banc) et le raisonnement (le banc d'essai) : sens du risque,
 * choix du contrat, niveau de couverture, pire scénario… Ces dernières sont surtout à choix numérotés, et leur
 * réponse ne dépend pas de la précision d'un calcul : on y juge la réflexion de l'IA, pas son arithmétique.
 */
public enum QuestionFermee {

    EXPOSITION_PHYSIQUE(1, Unite.DOLLARS, "Exposition physique",
            f -> "Quelle est l'exposition totale de mes positions physiques ?",
            FichePositions::aDuPhysique, FichePositions::physique),
    EXPOSITION_CONTRATS(1, Unite.DOLLARS, "Exposition des contrats",
            f -> "Quelle est l'exposition totale de mes contrats à terme ?",
            FichePositions::aDesContrats, FichePositions::contrats),
    EXPOSITION_NETTE(1, Unite.DOLLARS, "Exposition nette",
            f -> "Quelle est mon exposition nette, positions physiques et contrats compris ?",
            f -> true, FichePositions::nette),
    EXPOSITION_BRUTE(2, Unite.DOLLARS, "Exposition brute",
            f -> "Quelle est mon exposition brute ?",
            f -> true, FichePositions::brute),
    PART_PLUS_GROSSE_POSITION(2, Unite.FRACTION, "Part de la plus grosse position",
            f -> "Quelle part de mon exposition brute représente ma plus grosse position ?",
            f -> f.lignes().size() >= 2, f -> f.plusGrosse() / f.brute()),
    PART_COMPENSEE(2, Unite.FRACTION, "Part compensée par les contrats",
            f -> "Quelle part de mon exposition physique mes contrats compensent-ils ?",
            f -> f.aDesContrats() && f.aDuPhysique() && f.physique() != 0, f -> -f.contrats() / f.physique()),
    CHOC_UNIFORME(2, Unite.DOLLARS, "Tous les prix à -10 %",
            f -> "Si tous les prix baissent de 10 %, de combien varie la valeur de mon portefeuille ?",
            f -> true, f -> -0.10 * f.nette()),
    CHOC_DIFFERENCIE(3, Unite.DOLLARS, "Physique à -30 %, contrats à -25 %",
            f -> "Si les prix de mes positions physiques baissent de 30 % et ceux de mes contrats de 25 %, "
                    + "de combien varie la valeur de mon portefeuille ?",
            f -> f.aDesContrats() && f.aDuPhysique(), f -> -0.30 * f.physique() - 0.25 * f.contrats()),
    CONTRATS_A_AJOUTER(3, Unite.CONTRATS, "Contrats à ajouter",
            f -> "Combien de contrats " + f.contratPrincipal().instrument()
                    + " faut-il ajouter pour ramener mon exposition nette au plus près de zéro ?",
            FichePositions::aDesContrats,
            f -> Math.round(-f.nette() / (f.contratPrincipal().taille() * f.contratPrincipal().prix()))),

    // ------------------------------------------------------------------ raisonnement (banc d'essai)

    HAUSSE_DES_PRIX(1, Unite.CHOIX, "Si tous les prix montent",
            f -> "Si tous les prix de l'énergie montent, que fait la valeur de mon portefeuille ?",
            f -> List.of("elle monte", "elle baisse"),
            QuestionFermee::nettementExpose,
            f -> f.nette() > 0 ? 1 : 2,
            f -> "L'exposition nette vaut " + dollars(f.nette()) + (f.nette() > 0
                    ? " : elle est positive, le portefeuille gagne quand les prix montent."
                    : " : elle est négative, le portefeuille perd quand les prix montent.")),
    SENS_DE_LA_COUVERTURE(1, Unite.CHOIX, "Acheter ou vendre pour se couvrir",
            f -> "Pour réduire mon risque de prix avec des contrats à terme, que dois-je faire ?",
            f -> List.of("acheter des contrats", "vendre des contrats"),
            QuestionFermee::nettementExpose,
            f -> f.nette() > 0 ? 2 : 1,
            f -> "L'exposition nette vaut " + dollars(f.nette()) + (f.nette() > 0
                    ? " : positive, on la compense en vendant des contrats."
                    : " : négative, on la compense en achetant des contrats.")),
    CONTRATS_DANS_UNE_CHUTE(1, Unite.CHOIX, "Les contrats si les prix chutent",
            f -> "Si tous les prix chutent de 50 %, que font mes contrats à terme ?",
            f -> List.of("ils me font gagner de l'argent", "ils m'en font perdre"),
            f -> f.aDesContrats() && f.contrats() != 0,
            f -> f.contrats() < 0 ? 1 : 2,
            f -> "Les contrats ont une exposition de " + dollars(f.contrats()) + (f.contrats() < 0
                    ? " : ce sont des ventes, une chute des prix les fait gagner " + dollars(-0.5 * f.contrats()) + "."
                    : " : ce sont des achats, une chute des prix leur fait perdre " + dollars(0.5 * f.contrats()) + ".")),
    POSITION_DOMINANTE(2, Unite.CHOIX, "Position la plus lourde",
            f -> "Quelle position pèse le plus dans mon portefeuille, en valeur absolue ?",
            f -> f.lignes().stream().map(l -> l.instrument() + " (" + (l.contrat() ? "contrat" : "physique") + ")").toList(),
            f -> ecartDominante(f) >= 1.2,
            f -> rangDominante(f) + 1,
            f -> {
                List<LigneFiche> tri = parPoids(f);
                return tri.get(0).instrument() + " pèse " + dollars(Math.abs(tri.get(0).exposition())) + ", contre "
                        + dollars(Math.abs(tri.get(1).exposition())) + " pour la suivante (" + tri.get(1).instrument() + ").";
            }),
    CONTRAT_ADAPTE(2, Unite.CHOIX, "Contrat qui couvre le stock",
            f -> "Pour couvrir mon stock de " + stock(f).orElseThrow().libelle() + ", quel contrat à terme convient le mieux ?",
            f -> ContratsDeCouverture.CONTRATS.stream().map(c -> c.code() + " (" + c.libelle() + ")").toList(),
            f -> stock(f).isPresent(),
            f -> ContratsDeCouverture.CONTRATS.indexOf(contratDuStock(f)) + 1,
            f -> stock(f).orElseThrow().libelle() + " se couvre avec le contrat " + contratDuStock(f).code() + " ("
                    + contratDuStock(f).libelle() + ")."),
    NIVEAU_DE_COUVERTURE(2, Unite.CHOIX, "Couverture trop forte ou trop faible",
            f -> "Mes contrats à terme compensent-ils mon exposition physique ?",
            f -> List.of("pas assez (moins de 75 %)", "à peu près (de 75 à 125 %)", "trop (plus de 125 %)"),
            f -> f.aDesContrats() && f.aDuPhysique() && f.physique() != 0
                    && Math.abs(compensee(f) - 0.75) >= 0.05 && Math.abs(compensee(f) - 1.25) >= 0.05,
            f -> compensee(f) < 0.75 ? 1 : compensee(f) <= 1.25 ? 2 : 3,
            f -> "Les contrats (" + dollars(f.contrats()) + ") compensent " + pourcentage(compensee(f))
                    + " de l'exposition physique (" + dollars(f.physique()) + ")."),
    EFFET_D_UNE_VENTE(2, Unite.CHOIX, "Vendre un contrat de plus",
            f -> "Si je vends un contrat " + f.contratPrincipal().instrument() + " de plus, que devient mon risque, "
                    + "c'est-à-dire la valeur absolue de mon exposition nette ?",
            f -> List.of("il augmente", "il diminue"),
            f -> f.aDesContrats() && Math.abs(f.nette()) >= 2 * valeurContrat(f),
            f -> Math.abs(f.nette() - valeurContrat(f)) < Math.abs(f.nette()) ? 2 : 1,
            f -> "Un contrat " + f.contratPrincipal().instrument() + " vaut " + dollars(valeurContrat(f)) + " : le vendre fait "
                    + "passer l'exposition nette de " + dollars(f.nette()) + " à " + dollars(f.nette() - valeurContrat(f)) + "."),
    PIRE_SCENARIO(3, Unite.CHOIX, "Scénario le plus coûteux",
            f -> "Lequel de ces scénarios me fait perdre le plus d'argent ?",
            f -> List.of("tous les prix baissent de 10 %", "tous les prix montent de 10 %",
                    "seuls les prix des produits physiques baissent de 20 %, ceux des contrats ne bougent pas"),
            f -> f.aDuPhysique() && ecartPireScenario(f) >= 0.02 * f.brute(),
            f -> rangPireScenario(f) + 1,
            f -> {
                double[] v = scenarios(f);
                return "Variation de la valeur : " + dollars(v[0]) + " dans le premier scénario, " + dollars(v[1])
                        + " dans le deuxième, " + dollars(v[2]) + " dans le troisième.";
            }),
    CONTRATS_POUR_LE_STOCK(3, Unite.CONTRATS, "Contrats pour couvrir le stock",
            f -> {
                ContratsDeCouverture.Contrat c = contratDuStock(f);
                return "Combien de contrats " + c.code() + " faudrait-il ajouter pour couvrir, unité pour unité, mon seul stock de "
                        + stock(f).orElseThrow().libelle() + " ? Un contrat " + c.code() + " porte sur "
                        + String.format(Locale.FRANCE, "%,.0f", c.taille()) + " " + pluriel(c.unite())
                        + ". Réponds par un nombre de contrats, positif pour un achat, négatif pour une vente.";
            },
            f -> List.of(),
            f -> stock(f).isPresent() && Math.abs(rapportStock(f)) >= 1
                    && Math.abs(Math.abs(rapportStock(f)) % 1 - 0.5) >= 0.1,
            f -> -Math.round(rapportStock(f)),
            f -> {
                ContratsDeCouverture.Contrat c = contratDuStock(f);
                LigneFiche s = stock(f).orElseThrow();
                return String.format(Locale.FRANCE, "%,.0f", Math.abs(s.quantite())) + " " + pluriel(s.unite()) + " / "
                        + String.format(Locale.FRANCE, "%,.0f", c.taille()) + " = "
                        + String.format(Locale.FRANCE, "%.2f", Math.abs(rapportStock(f))) + ", soit "
                        + Math.round(Math.abs(rapportStock(f))) + " contrats à " + (s.quantite() > 0 ? "vendre." : "acheter.");
            });

    /** Comment se compare une réponse : au centime, à 0,01 point de pourcentage, au contrat près, au choix exact. */
    public enum Unite {
        DOLLARS, FRACTION, CONTRATS, CHOIX
    }

    /** Calcul : l'analyste et le premier banc. Raisonnement : le banc d'essai. */
    public enum Famille {
        CALCUL, RAISONNEMENT
    }

    private final int niveau;
    private final Unite unite;
    private final Famille famille;
    private final String libelle;
    private final Function<FichePositions, String> enonce;
    private final Function<FichePositions, List<String>> options;
    private final Predicate<FichePositions> applicable;
    private final ToDoubleFunction<FichePositions> reference;
    private final Function<FichePositions, String> explication;

    /** Question de calcul. */
    QuestionFermee(int niveau, Unite unite, String libelle, Function<FichePositions, String> enonce,
                   Predicate<FichePositions> applicable, ToDoubleFunction<FichePositions> reference) {
        this(niveau, unite, Famille.CALCUL, libelle, enonce, f -> List.of(), applicable, reference, f -> null);
    }

    /** Question de raisonnement : ses choix numérotés (vide pour un nombre) et l'explication de sa bonne réponse. */
    QuestionFermee(int niveau, Unite unite, String libelle, Function<FichePositions, String> enonce,
                   Function<FichePositions, List<String>> options, Predicate<FichePositions> applicable,
                   ToDoubleFunction<FichePositions> reference, Function<FichePositions, String> explication) {
        this(niveau, unite, Famille.RAISONNEMENT, libelle, enonce, options, applicable, reference, explication);
    }

    QuestionFermee(int niveau, Unite unite, Famille famille, String libelle, Function<FichePositions, String> enonce,
                   Function<FichePositions, List<String>> options, Predicate<FichePositions> applicable,
                   ToDoubleFunction<FichePositions> reference, Function<FichePositions, String> explication) {
        this.niveau = niveau;
        this.unite = unite;
        this.famille = famille;
        this.libelle = libelle;
        this.enonce = enonce;
        this.options = options;
        this.applicable = applicable;
        this.reference = reference;
        this.explication = explication;
    }

    /** 1 : une somme ; 2 : deux étapes ; 3 : deux sommes distinctes ou un arrondi. */
    public int niveau() {
        return niveau;
    }

    public Unite unite() {
        return unite;
    }

    public Famille famille() {
        return famille;
    }

    public String libelle() {
        return libelle;
    }

    /** Le texte envoyé à l'IA ; pour une question à choix, suivi des choix numérotés. */
    public String enonce(FichePositions fiche) {
        String texte = enonce.apply(fiche);
        if (unite != Unite.CHOIX) {
            return texte;
        }
        List<String> choix = options(fiche);
        return texte + " Réponds par le numéro de ton choix : " + String.join(" ; ",
                IntStream.range(0, choix.size()).mapToObj(i -> (i + 1) + ") " + choix.get(i)).toList()) + ".";
    }

    /** Les choix proposés, dans l'ordre de leur numéro ; vide si la réponse est un nombre. */
    public List<String> options(FichePositions fiche) {
        return options.apply(fiche);
    }

    /** « 2) vendre des contrats » pour le choix 2 ; « choix 7 (n'existe pas) » pour un numéro hors liste. */
    public String libelleChoix(FichePositions fiche, double valeur) {
        List<String> choix = options(fiche);
        int numero = (int) valeur;
        if (numero != valeur || numero < 1 || numero > choix.size()) {
            return "choix " + (valeur == Math.rint(valeur) ? String.valueOf((long) valeur) : String.valueOf(valeur)) + " (n'existe pas)";
        }
        return numero + ") " + choix.get(numero - 1);
    }

    /** Pourquoi la bonne réponse est celle-là ; vide pour une question de calcul. */
    public String explication(FichePositions fiche) {
        return explication.apply(fiche);
    }

    /** Faux quand la question n'a pas de sens sur ces positions (par exemple, aucune couverture). */
    public boolean applicable(FichePositions fiche) {
        return !fiche.lignes().isEmpty() && applicable.test(fiche);
    }

    /** La bonne réponse, calculée par l'application à partir de la même fiche que celle reçue par l'IA. */
    public double reference(FichePositions fiche) {
        return reference.applyAsDouble(fiche);
    }

    /** Les questions d'une famille, dans l'ordre. */
    public static List<QuestionFermee> valeurs(Famille famille) {
        return Arrays.stream(values()).filter(q -> q.famille == famille).toList();
    }

    /** Question d'un identifiant d'échange : « EXPOSITION_NETTE » ou, au banc d'essai, « P3/EXPOSITION_NETTE ». */
    public static QuestionFermee depuisIdentifiant(String identifiant) {
        return valueOf(identifiant.substring(identifiant.lastIndexOf('/') + 1));
    }

    // ------------------------------------------------------------------ outils des questions de raisonnement

    /** Une exposition nette d'au moins 5 % de l'exposition brute : son signe ne dépend pas d'un calcul au centime. */
    private static boolean nettementExpose(FichePositions f) {
        return Math.abs(f.nette()) >= 0.05 * f.brute();
    }

    private static List<LigneFiche> parPoids(FichePositions f) {
        List<LigneFiche> tri = new ArrayList<>(f.lignes());
        tri.sort(Comparator.comparingDouble((LigneFiche l) -> -Math.abs(l.exposition())));
        return tri;
    }

    /** La plus lourde divisée par la suivante ; 0 avec moins de deux positions. */
    private static double ecartDominante(FichePositions f) {
        if (f.lignes().size() < 2) {
            return 0;
        }
        List<LigneFiche> tri = parPoids(f);
        double suivante = Math.abs(tri.get(1).exposition());
        return suivante == 0 ? Double.POSITIVE_INFINITY : Math.abs(tri.get(0).exposition()) / suivante;
    }

    private static int rangDominante(FichePositions f) {
        return f.lignes().indexOf(parPoids(f).get(0));
    }

    /** Le produit physique le plus lourd, s'il a un contrat de couverture. */
    private static Optional<LigneFiche> stock(FichePositions f) {
        return f.lignes().stream().filter(l -> !l.contrat())
                .max(Comparator.comparingDouble(l -> Math.abs(l.exposition())))
                .filter(l -> ContratsDeCouverture.pour(l.instrument()).isPresent());
    }

    private static ContratsDeCouverture.Contrat contratDuStock(FichePositions f) {
        return ContratsDeCouverture.pour(stock(f).orElseThrow().instrument()).orElseThrow();
    }

    /** Quantité du stock en nombre de contrats (signée). */
    private static double rapportStock(FichePositions f) {
        return stock(f).orElseThrow().quantite() / contratDuStock(f).taille();
    }

    private static double compensee(FichePositions f) {
        return -f.contrats() / f.physique();
    }

    private static double valeurContrat(FichePositions f) {
        return f.contratPrincipal().taille() * f.contratPrincipal().prix();
    }

    /** Variation de la valeur : tout à -10 %, tout à +10 %, physique seul à -20 %. */
    private static double[] scenarios(FichePositions f) {
        return new double[] {-0.10 * f.nette(), 0.10 * f.nette(), -0.20 * f.physique()};
    }

    private static int rangPireScenario(FichePositions f) {
        double[] v = scenarios(f);
        int pire = 0;
        for (int i = 1; i < v.length; i++) {
            if (v[i] < v[pire]) {
                pire = i;
            }
        }
        return pire;
    }

    /** Écart entre le pire scénario et le suivant. */
    private static double ecartPireScenario(FichePositions f) {
        double[] v = scenarios(f).clone();
        Arrays.sort(v);
        return v[1] - v[0];
    }

    private static String dollars(double montant) {
        return String.format(Locale.FRANCE, "%,.0f $", montant);
    }

    private static String pourcentage(double part) {
        return String.format(Locale.FRANCE, "%.0f %%", part * 100);
    }

    private static String pluriel(String unite) {
        return unite.equals("MMBtu") ? unite : unite + "s";
    }
}
