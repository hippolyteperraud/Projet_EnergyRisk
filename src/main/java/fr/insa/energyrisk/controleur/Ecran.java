package fr.insa.energyrisk.controleur;

/** Les neuf écrans de l'application, chacun décrit par une fenêtre FXML (ressources fr/insa/energyrisk/vue/). */
public enum Ecran {
    PRINCIPALE("principale.fxml", "EnergyRisk"),
    POSITION("position.fxml", "Position"),
    PARAMETRES("parametres.fxml", "Paramètres"),
    RISQUE("risque.fxml", "Risque"),
    COUVERTURE("couverture.fxml", "Couverture"),
    CRISES("crises.fxml", "Crises"),
    ANALYSTE_IA("analyste_ia.fxml", "Analyste IA"),
    BANC_ESSAI("banc_essai.fxml", "Banc d'essai de l'IA"),
    COMPARAISON_IA("comparaison_ia.fxml", "Comparer les IA");

    private final String fichierFxml;
    private final String titre;

    Ecran(String fichierFxml, String titre) {
        this.fichierFxml = fichierFxml;
        this.titre = titre;
    }

    public String fichierFxml() {
        return fichierFxml;
    }

    public String titre() {
        return titre;
    }
}
