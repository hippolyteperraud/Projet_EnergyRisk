package fr.insa.energyrisk;

import fr.insa.energyrisk.controleur.ControleurPrincipal;
import fr.insa.energyrisk.controleur.ExecuteurTaches;
import fr.insa.energyrisk.controleur.Navigation;
import fr.insa.energyrisk.modele.domaine.port.ModulePython;
import javafx.util.Callback;

/** Crée les contrôleurs demandés par les fenêtres FXML et leur injecte leurs dépendances par constructeur. */
public class FabriqueControleurs implements Callback<Class<?>, Object> {

    private final ModulePython python;
    private final Navigation navigation;
    private final ExecuteurTaches executeur;

    public FabriqueControleurs(ModulePython python, Navigation navigation, ExecuteurTaches executeur) {
        this.python = python;
        this.navigation = navigation;
        this.executeur = executeur;
    }

    @Override
    public Object call(Class<?> type) {
        if (type == ControleurPrincipal.class) {
            return new ControleurPrincipal(python, navigation, executeur);
        }
        throw new IllegalArgumentException("Aucun contrôleur prévu pour " + type.getName());
    }
}
