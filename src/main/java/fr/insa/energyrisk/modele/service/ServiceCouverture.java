package fr.insa.energyrisk.modele.service;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.couverture.ComparaisonCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.EvaluateurCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.EvaluationStrategie;
import fr.insa.energyrisk.modele.domaine.couverture.PropositionCouverture;
import fr.insa.energyrisk.modele.domaine.couverture.StrategieCouverture;
import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.port.DepotMarche;
import fr.insa.energyrisk.modele.domaine.port.DepotPortefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.risque.MethodeRisque;
import fr.insa.energyrisk.modele.domaine.risque.ParametresRisque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalDouble;

/**
 * UC4 : compare les stratégies de couverture et la couverture actuelle, sur tous les contrats du catalogue et
 * sur la même fenêtre. La covariance est estimée à la fréquence et sur la fenêtre des paramètres ; la VaR et la CVaR
 * de chaque portefeuille couvert sont celles de l'écran Risque (variations quotidiennes, méthode historique).
 * L'écran n'écrit rien : l'utilisateur ajoute lui-même les contrats qu'il retient.
 */
public class ServiceCouverture {

    /** Observations communes minimales pour estimer une couverture, selon la fréquence. */
    public static final int OBSERVATIONS_MIN_QUOTIDIENNES = 250;
    public static final int OBSERVATIONS_MIN_HEBDOMADAIRES = 52;
    private static final String COUVERTURE_ACTUELLE = "Votre couverture actuelle";

    private final DepotMarche marche;
    private final DepotPortefeuille portefeuilles;
    private final ServiceParametres parametres;
    private final List<StrategieCouverture> strategies;
    private final EvaluateurCouverture evaluateur;
    private final MethodeRisque historique;

    public ServiceCouverture(DepotMarche marche, DepotPortefeuille portefeuilles, ServiceParametres parametres,
                             List<StrategieCouverture> strategies, EvaluateurCouverture evaluateur,
                             MethodeRisque historique) {
        this.marche = marche;
        this.portefeuilles = portefeuilles;
        this.parametres = parametres;
        this.strategies = List.copyOf(strategies);
        this.evaluateur = evaluateur;
        this.historique = historique;
    }

    /** Paramètres en vigueur : niveau de confiance et horizon de la VaR affichée. */
    public Parametres parametres() {
        return parametres.lire();
    }

    public ComparaisonCouverture comparer() {
        List<ContratATerme> contrats = marche.catalogue().contrats();
        if (contrats.isEmpty()) {
            throw new ExceptionMetier("CONTRATS", "Aucun contrat à terme en base : mettez d'abord à jour les prix.");
        }
        Portefeuille portefeuille = portefeuilles.charger();
        PrixCourants prix = marche.prixCourants();
        Expositions physique = physique(portefeuille, prix);
        Expositions couverture = portefeuille.expositionsCouverture(prix);
        Parametres p = parametres.lire();
        MatriceVariations estimation = estimation(physique, contrats, p.frequenceCouverture(), p.fenetreCouvertureSemaines());
        Covariance cov = estimation.covariance();

        ParametresRisque pr = p.risque();
        List<Instrument> instrumentsRisque = new ArrayList<>(physique.instruments());
        instrumentsRisque.addAll(contrats);
        MatriceVariations quotidiennes = marche.variations(instrumentsRisque, Frequence.QUOTIDIENNE, pr.fenetreJours());
        if (quotidiennes.nombreObservations() < ServiceRisque.OBSERVATIONS_MIN_QUOTIDIENNES) {
            throw new ExceptionMetier("FENETRE_COURTE", "Seulement " + quotidiennes.nombreObservations()
                    + " variations quotidiennes communes pour mesurer le risque (au moins "
                    + ServiceRisque.OBSERVATIONS_MIN_QUOTIDIENNES + ").");
        }

        List<EvaluationStrategie> evaluations = new ArrayList<>();
        for (StrategieCouverture strategie : strategies) {
            PropositionCouverture proposition = evaluateur.evaluer(strategie, physique, contrats, cov, prix);
            Expositions x = physique.plus(new Portefeuille(proposition.positions()).expositionsCouverture(prix));
            evaluations.add(new EvaluationStrategie(proposition, historique.calculer(x, quotidiennes, pr)));
        }
        EvaluationStrategie actuelle = null;
        if (!portefeuille.couvertures().isEmpty()) {
            PropositionCouverture proposition = new PropositionCouverture(COUVERTURE_ACTUELLE, portefeuille.couvertures(),
                    evaluateur.efficacite(physique, couverture, cov), List.of());
            actuelle = new EvaluationStrategie(proposition, historique.calculer(physique.plus(couverture), quotidiennes, pr));
        }
        return new ComparaisonCouverture(evaluations, actuelle, physique.total(), couverture.total(),
                p.frequenceCouverture(), estimation.debut(), estimation.fin(), estimation.nombreObservations());
    }

    /**
     * Efficacité de la couverture actuelle, à la fréquence et sur la fenêtre des paramètres ;
     * vide sans position physique ou sans couverture, ou si les données manquent.
     */
    public OptionalDouble efficaciteActuelle() {
        Portefeuille portefeuille = portefeuilles.charger();
        if (portefeuille.physiques().isEmpty() || portefeuille.couvertures().isEmpty()) {
            return OptionalDouble.empty();
        }
        try {
            PrixCourants prix = marche.prixCourants();
            Expositions physique = physique(portefeuille, prix);
            List<ContratATerme> contrats = portefeuille.couvertures().stream()
                    .map(position -> (ContratATerme) position.getInstrument()).distinct().toList();
            Parametres p = parametres.lire();
            Covariance cov = estimation(physique, contrats, p.frequenceCouverture(), p.fenetreCouvertureSemaines())
                    .covariance();
            return OptionalDouble.of(evaluateur.efficacite(physique, portefeuille.expositionsCouverture(prix), cov));
        } catch (ExceptionMetier donneesInsuffisantes) {
            return OptionalDouble.empty();
        }
    }

    /** Variations des produits et des contrats sur la fenêtre d'estimation, vérifiées en nombre. */
    private MatriceVariations estimation(Expositions physique, List<ContratATerme> contrats, Frequence frequence, int semaines) {
        List<Instrument> instruments = new ArrayList<>(new LinkedHashSet<>(physique.instruments()));
        contrats.stream().filter(c -> !instruments.contains(c)).forEach(instruments::add);
        int observations = frequence == Frequence.QUOTIDIENNE ? semaines * 5 : semaines;
        int minimum = frequence == Frequence.QUOTIDIENNE ? OBSERVATIONS_MIN_QUOTIDIENNES : OBSERVATIONS_MIN_HEBDOMADAIRES;
        MatriceVariations variations = marche.variations(instruments, frequence, observations);
        if (variations.nombreObservations() < minimum) {
            throw new ExceptionMetier("FENETRE_COURTE", "Seulement " + variations.nombreObservations()
                    + " variations communes aux produits et aux contrats (au moins " + minimum
                    + ") : mettez à jour les prix ou réduisez la fenêtre dans les paramètres.");
        }
        return variations;
    }

    private static Expositions physique(Portefeuille portefeuille, PrixCourants prix) {
        if (portefeuille.physiques().isEmpty()) {
            throw new ExceptionMetier("AUCUN_PHYSIQUE", "Aucune position physique à couvrir : ajoutez-en une dans l'écran principal.");
        }
        return portefeuille.expositionsPhysiques(prix);
    }
}
