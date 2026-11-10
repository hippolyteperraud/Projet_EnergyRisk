package fr.insa.energyrisk;

import fr.insa.energyrisk.controleur.ControleurPosition;
import fr.insa.energyrisk.controleur.ControleurPrincipal;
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
            return new ControleurPrincipal(services.positions(), services.donnees(), navigation, executeur);
        }
        if (type == ControleurPosition.class) {
            return new ControleurPosition(services.positions());
        }
        throw new IllegalArgumentException("Aucun contrôleur prévu pour " + type.getName());
    }
}
