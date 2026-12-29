package fr.insa.energyrisk.modele.domaine.ia;

import java.util.List;

/**
 * Bilan d'un passage du banc sur plusieurs modèles : la comparaison qui en résulte, les questions posées, la dépense
 * de ce passage en dollars, et ce qui l'a écourté (plafond de dépense atteint, budget de jetons, modèle écarté).
 */
public record LancementComparaison(ResultatComparaison resultat, int posees, double depense, boolean plafondAtteint,
                                   List<String> remarques) {

    public LancementComparaison {
        remarques = List.copyOf(remarques);
    }
}
