package fr.insa.energyrisk.modele.domaine.couverture;

import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import java.util.List;
import java.util.Map;

/** Référence : aucune position de couverture. */
public class SansCouverture implements StrategieCouverture {

    @Override
    public String nom() {
        return "Sans couverture";
    }

    @Override
    public Expositions expositionsCibles(Expositions physique, List<ContratATerme> contrats, Covariance cov) {
        return new Expositions(Map.of());
    }
}
