package fr.insa.energyrisk.modele.service;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.port.DepotPortefeuille;
import java.util.List;

/** UC8 : lecture et enregistrement des paramètres, après validation. */
public class ServiceParametres {

    private final DepotPortefeuille portefeuilles;

    public ServiceParametres(DepotPortefeuille portefeuilles) {
        this.portefeuilles = portefeuilles;
    }

    public Parametres lire() {
        return portefeuilles.chargerParametres();
    }

    public void enregistrer(Parametres parametres) {
        List<String> erreurs = parametres.valider();
        if (!erreurs.isEmpty()) {
            throw new ExceptionMetier("PARAMETRES_INVALIDES", String.join("\n", erreurs));
        }
        portefeuilles.enregistrerParametres(parametres);
    }
}
