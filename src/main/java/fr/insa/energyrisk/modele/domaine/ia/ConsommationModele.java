package fr.insa.energyrisk.modele.domaine.ia;

/**
 * Consommation cumulée d'un modèle : échanges, jetons, dont ceux détaillés en entrée et en sortie ;
 * {@code jetonsSansDetail} : jetons des échanges enregistrés sans ce détail, comptés au prix de sortie.
 */
public record ConsommationModele(String modele, int echanges, long jetons, long jetonsEntree, long jetonsSortie,
                                 long jetonsSansDetail) {

    /** Coût en dollars, aux tarifs du modèle. */
    public double cout(ModeleIA tarifs) {
        return tarifs.cout(jetonsEntree, jetonsSortie + jetonsSansDetail);
    }
}
