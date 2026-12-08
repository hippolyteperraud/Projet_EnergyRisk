package fr.insa.energyrisk.modele.domaine.ia;

import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * Les seules questions qu'on peut poser à l'IA (D15). Chacune appelle un seul nombre, calculable à partir des seules
 * positions, et l'application en connaît la bonne réponse : on sait donc toujours si l'IA a juste ou non.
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
            f -> Math.round(-f.nette() / (f.contratPrincipal().taille() * f.contratPrincipal().prix())));

    /** Comment se compare une réponse : au centime, à 0,01 point de pourcentage, au contrat près. */
    public enum Unite {
        DOLLARS, FRACTION, CONTRATS
    }

    private final int niveau;
    private final Unite unite;
    private final String libelle;
    private final Function<FichePositions, String> enonce;
    private final Predicate<FichePositions> applicable;
    private final ToDoubleFunction<FichePositions> reference;

    QuestionFermee(int niveau, Unite unite, String libelle, Function<FichePositions, String> enonce,
                   Predicate<FichePositions> applicable, ToDoubleFunction<FichePositions> reference) {
        this.niveau = niveau;
        this.unite = unite;
        this.libelle = libelle;
        this.enonce = enonce;
        this.applicable = applicable;
        this.reference = reference;
    }

    /** 1 : une somme ; 2 : deux étapes ; 3 : deux sommes distinctes ou un arrondi. */
    public int niveau() {
        return niveau;
    }

    public Unite unite() {
        return unite;
    }

    public String libelle() {
        return libelle;
    }

    public String enonce(FichePositions fiche) {
        return enonce.apply(fiche);
    }

    /** Faux quand la question n'a pas de sens sur ces positions (par exemple, aucune couverture). */
    public boolean applicable(FichePositions fiche) {
        return !fiche.lignes().isEmpty() && applicable.test(fiche);
    }

    /** La bonne réponse, calculée par l'application à partir de la même fiche que celle reçue par l'IA. */
    public double reference(FichePositions fiche) {
        return reference.applyAsDouble(fiche);
    }

    /** Question d'un identifiant d'échange : « EXPOSITION_NETTE » ou, au banc d'essai, « P3/EXPOSITION_NETTE ». */
    public static QuestionFermee depuisIdentifiant(String identifiant) {
        return valueOf(identifiant.substring(identifiant.lastIndexOf('/') + 1));
    }
}
