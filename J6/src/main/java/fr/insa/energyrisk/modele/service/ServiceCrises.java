package fr.insa.energyrisk.modele.service;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.crise.CriseHistorique;
import fr.insa.energyrisk.modele.domaine.crise.ResultatCrise;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.port.DepotMarche;
import fr.insa.energyrisk.modele.domaine.port.DepotPortefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import java.util.List;

/** UC5 : crises historiques appliquées au portefeuille actuel. */
public class ServiceCrises {

    private final DepotMarche marche;
    private final DepotPortefeuille portefeuilles;

    public ServiceCrises(DepotMarche marche, DepotPortefeuille portefeuilles) {
        this.marche = marche;
        this.portefeuilles = portefeuilles;
    }

    public List<CriseHistorique> crisesPredefinies() {
        return CriseHistorique.predefinies();
    }

    public ResultatCrise evaluer(CriseHistorique crise) {
        Portefeuille portefeuille = portefeuilles.charger();
        if (portefeuille.physiques().isEmpty()) {
            throw new ExceptionMetier("AUCUN_PHYSIQUE", "Aucune position physique : la crise n'a rien à éprouver.");
        }
        PrixCourants prix = marche.prixCourants();
        return crise.evaluer(portefeuille.expositionsPhysiques(prix), portefeuille.expositionsCouverture(prix), marche);
    }
}
