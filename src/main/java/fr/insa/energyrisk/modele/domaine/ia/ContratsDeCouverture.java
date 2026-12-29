package fr.insa.energyrisk.modele.domaine.ia;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Le contrat à terme qui couvre chaque produit physique : sa famille dans le catalogue du pipeline (le propane, sans
 * contrat à lui, n'en a pas ici), avec la taille et l'unité de chaque contrat. Sert aux questions de raisonnement.
 */
public final class ContratsDeCouverture {

    /** Un contrat à terme : code, libellé court, nombre d'unités par contrat, unité. */
    public record Contrat(String code, String libelle, double taille, String unite) {
    }

    /** Les quatre contrats, dans l'ordre où ils sont proposés à l'IA. */
    public static final List<Contrat> CONTRATS = List.of(
            new Contrat("CL", "pétrole brut WTI", 1_000, "baril"),
            new Contrat("HO", "fioul et diesel", 42_000, "gallon"),
            new Contrat("RB", "essence", 42_000, "gallon"),
            new Contrat("NG", "gaz naturel", 10_000, "MMBtu"));

    private static final Map<String, String> CONTRAT_DU_PRODUIT = Map.of(
            "WTI", "CL", "BRENT", "CL", "ESSENCE", "RB", "FIOUL", "HO", "KEROSENE", "HO", "DIESEL_LA", "HO", "DIESEL_NY", "HO",
            "GAZ", "NG");

    private ContratsDeCouverture() {
    }

    /** Le contrat qui couvre ce produit physique ; vide s'il n'en a pas. */
    public static Optional<Contrat> pour(String produit) {
        String code = CONTRAT_DU_PRODUIT.get(produit);
        return CONTRATS.stream().filter(c -> c.code().equals(code)).findFirst();
    }
}
