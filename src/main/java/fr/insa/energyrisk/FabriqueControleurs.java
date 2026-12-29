package fr.insa.energyrisk;

import fr.insa.energyrisk.controleur.ControleurAnalysteIA;
import fr.insa.energyrisk.controleur.ControleurBancEssai;
import fr.insa.energyrisk.controleur.ControleurComparaisonIA;
import fr.insa.energyrisk.controleur.ControleurCouverture;
import fr.insa.energyrisk.controleur.ControleurCrises;
import fr.insa.energyrisk.controleur.ControleurParametres;
import fr.insa.energyrisk.controleur.ControleurPosition;
import fr.insa.energyrisk.controleur.ControleurPrincipal;
import fr.insa.energyrisk.controleur.ControleurRisque;
import fr.insa.energyrisk.controleur.ExecuteurTaches;
import fr.insa.energyrisk.controleur.Navigation;
import javafx.util.Callback;

/** Crée les contrôleurs demandés par les fenêtres FXML et leur injecte leurs dépendances par constructeur. */
public class FabriqueControleurs implements Callback<Class<?>, Object> {

    private final Services services;
    private final Navigation navigation;
    private final ExecuteurTaches executeur;

    public FabriqueControleurs(Services services, Navigation navigation, ExecuteurTaches executeur) {
        this.services = services;
        this.navigation = navigation;
        this.executeur = executeur;
    }

    @Override
    public Object call(Class<?> type) {
        if (type == ControleurPrincipal.class) {
            return new ControleurPrincipal(services.positions(), services.risque(), services.couverture(),
                    services.donnees(), navigation, executeur);
        }
        if (type == ControleurPosition.class) {
            return new ControleurPosition(services.positions());
        }
        if (type == ControleurParametres.class) {
            return new ControleurParametres(services.parametres());
        }
        if (type == ControleurRisque.class) {
            return new ControleurRisque(services.risque(), executeur);
        }
        if (type == ControleurCouverture.class) {
            return new ControleurCouverture(services.couverture(), executeur);
        }
        if (type == ControleurCrises.class) {
            return new ControleurCrises(services.crises(), executeur);
        }
        if (type == ControleurAnalysteIA.class) {
            return new ControleurAnalysteIA(services.analyste(), executeur);
        }
        if (type == ControleurBancEssai.class) {
            return new ControleurBancEssai(services.banc(), services.comparaison(), executeur);
        }
        if (type == ControleurComparaisonIA.class) {
            return new ControleurComparaisonIA(services.comparaison(), executeur);
        }
        throw new IllegalArgumentException("Aucun contrôleur prévu pour " + type.getName());
    }
}
