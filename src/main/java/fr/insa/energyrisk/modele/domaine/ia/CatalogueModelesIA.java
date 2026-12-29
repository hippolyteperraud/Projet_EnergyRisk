package fr.insa.energyrisk.modele.domaine.ia;

import java.util.List;
import java.util.Optional;

/**
 * Modèles proposés à la comparaison, avec leurs tarifs relevés à une date ({@code tarifsDu}) sur une source
 * ({@code source}). Un nom peut porter un effort de raisonnement, « gpt-5-nano@low » : c'est un autre modèle pour le
 * banc (ses réponses ne se mélangent pas), au tarif du modèle de base.
 */
public record CatalogueModelesIA(String tarifsDu, String source, List<ModeleIA> modeles) {

    /** Sépare le nom d'API de l'effort de raisonnement facultatif. */
    public static final char SEPARATEUR_EFFORT = '@';

    public CatalogueModelesIA {
        modeles = List.copyOf(modeles);
    }

    public static CatalogueModelesIA vide() {
        return new CatalogueModelesIA("", "", List.of());
    }

    /** « gpt-5-nano@low » -> « gpt-5-nano ». */
    public static String nomApi(String nom) {
        int i = nom.indexOf(SEPARATEUR_EFFORT);
        return i < 0 ? nom : nom.substring(0, i);
    }

    /** « gpt-5-nano@low » -> « low » ; vide sans effort. */
    public static Optional<String> effort(String nom) {
        int i = nom.indexOf(SEPARATEUR_EFFORT);
        return i < 0 || i == nom.length() - 1 ? Optional.empty() : Optional.of(nom.substring(i + 1));
    }

    public Optional<ModeleIA> trouver(String nom) {
        String api = nomApi(nom);
        return modeles.stream().filter(m -> m.nom().equals(nom)).findFirst()
                .or(() -> modeles.stream().filter(m -> m.nom().equals(api)).findFirst())
                .map(m -> new ModeleIA(nom, m.prixEntree(), m.prixSortie(), m.raisonnement() || effort(nom).isPresent(), m.note()));
    }

    /** Le modèle du catalogue, ou, à défaut, ce nom au tarif des paramètres. */
    public ModeleIA ou(String nom, double tarifMillionJetons) {
        return trouver(nom).orElseGet(() -> ModeleIA.horsCatalogue(nom, tarifMillionJetons));
    }
}
