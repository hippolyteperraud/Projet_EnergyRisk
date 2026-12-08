package fr.insa.energyrisk.modele.service;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.port.DepotMarche;
import fr.insa.energyrisk.modele.domaine.port.DepotPortefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.risque.MethodeRisque;
import fr.insa.energyrisk.modele.domaine.risque.ParametresRisque;
import fr.insa.energyrisk.modele.domaine.risque.ResultatRisque;
import java.util.List;

/** UC3 : VaR et CVaR du portefeuille (physique et couverture) par chaque méthode ; corrélations. */
public class ServiceRisque {

    /** Observations communes minimales pour un calcul en variations quotidiennes (document 3). */
    public static final int OBSERVATIONS_MIN_QUOTIDIENNES = 250;

    private final DepotMarche marche;
    private final DepotPortefeuille portefeuilles;
    private final ServiceParametres parametres;
    private final List<MethodeRisque> methodes;

    public ServiceRisque(DepotMarche marche, DepotPortefeuille portefeuilles, ServiceParametres parametres,
                         List<MethodeRisque> methodes) {
        this.marche = marche;
        this.portefeuilles = portefeuilles;
        this.parametres = parametres;
        this.methodes = List.copyOf(methodes);
    }

    public List<ResultatRisque> mesurer() {
        return mesurer(expositions(portefeuilles.charger()));
    }

    /** Risque d'expositions données (par exemple un portefeuille couvert simulé), mêmes paramètres et fenêtre. */
    public List<ResultatRisque> mesurer(Expositions x) {
        ParametresRisque p = parametres.lire().risque();
        MatriceVariations variations = variations(x, p.fenetreJours());
        return methodes.stream().map(methode -> methode.calculer(x, variations, p)).toList();
    }

    /** Paramètres de risque en vigueur, rappelés à côté des résultats (EF-R3). */
    public ParametresRisque parametres() {
        return parametres.lire().risque();
    }

    /** Corrélations des variations quotidiennes des instruments détenus (EF-R5). */
    public Covariance correlations() {
        Expositions x = expositions(portefeuilles.charger());
        return variations(x, parametres.lire().risque().fenetreJours()).covariance();
    }

    Expositions expositions(Portefeuille portefeuille) {
        if (portefeuille.positions().isEmpty()) {
            throw new ExceptionMetier("PORTEFEUILLE_VIDE", "Aucune position : ajoutez d'abord une position.");
        }
        PrixCourants prix = marche.prixCourants();
        return portefeuille.expositionsPhysiques(prix).plus(portefeuille.expositionsCouverture(prix));
    }

    private MatriceVariations variations(Expositions x, int fenetre) {
        MatriceVariations variations = marche.variations(x.instruments(), Frequence.QUOTIDIENNE, fenetre);
        if (variations.nombreObservations() < OBSERVATIONS_MIN_QUOTIDIENNES) {
            throw new ExceptionMetier("FENETRE_COURTE", "Seulement " + variations.nombreObservations()
                    + " variations quotidiennes communes aux instruments (au moins "
                    + OBSERVATIONS_MIN_QUOTIDIENNES + ") : mettez à jour les données.");
        }
        return variations;
    }
}
