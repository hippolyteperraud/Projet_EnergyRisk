package fr.insa.energyrisk.modele.domaine.couverture;

import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import java.util.List;

/** Stratégie de couverture (patron Stratégie, D3). */
public interface StrategieCouverture {

    String nom();

    /**
     * Montants G (en dollars, signés) à prendre sur chaque contrat autorisé pour couvrir les
     * expositions physiques ; un contrat absent du résultat n'est pas utilisé.
     */
    Expositions expositionsCibles(Expositions physique, List<ContratATerme> contrats, Covariance cov);
}
