package fr.insa.energyrisk.modele.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.doubles.DepotIAMemoire;
import fr.insa.energyrisk.doubles.DepotPortefeuilleMemoire;
import fr.insa.energyrisk.doubles.IA;
import fr.insa.energyrisk.doubles.Marche;
import fr.insa.energyrisk.doubles.Synthetique;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CalculScores;
import fr.insa.energyrisk.modele.domaine.ia.ComparaisonModeles;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.EstimationCout;
import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.LancementComparaison;
import fr.insa.energyrisk.modele.domaine.ia.ModeleIA;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.ia.ResultatComparaison;
import fr.insa.energyrisk.modele.domaine.ia.Verificateur;
import fr.insa.energyrisk.modele.domaine.port.ModeleLangage;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Comparaison de plusieurs modèles et choix du modèle de l'analyste, sur des doubles. Le modèle simulé répond selon
 * son nom : « modele-a » juste, « modele-b » 10 % trop haut, « inconnu » n'existe pas, « sans-credit » n'a plus de crédit.
 * Chaque réponse : 1 000 jetons lus et 200 écrits (catalogue du double : modele-a 1 $ / 2 $, modele-b 0,5 $ / 4 $).
 */
class ServicesComparaisonIATest {

    final DepotPortefeuilleMemoire portefeuilles = new DepotPortefeuilleMemoire();
    final ServiceParametres parametres = new ServiceParametres(portefeuilles);
    final BancEssai banc = BancEssai.complet("banc-test", portefeuillesDuBanc());
    final DepotIAMemoire depotIA = new DepotIAMemoire(banc);
    final Map<String, Integer> envois = new LinkedHashMap<>();
    final ModeleLangage modele = (prompt, fiche, question, nom) -> {
        envois.merge(nom, 1, Integer::sum);
        return switch (nom) {
            case "inconnu" -> throw new ExceptionMetier("MODELE_IA_INCONNU", "Le modèle « inconnu » est inconnu de l'API.");
            case "sans-credit" -> throw new ExceptionMetier("CREDIT_IA", "Plus de crédit.");
            case "illisible" -> throw new ExceptionMetier("REPONSE_HORS_FORMAT", "Réponse de l'IA hors format.");
            case "modele-b" -> reponse(juste(fiche, question) * 1.1);
            default -> reponse(juste(fiche, question));
        };
    };
    final ServiceAnalysteIA analyste = new ServiceAnalysteIA(Synthetique.depot(), portefeuilles, depotIA, modele,
            new Verificateur(), parametres);
    final ServiceComparaisonModeles comparaison = new ServiceComparaisonModeles(depotIA, analyste,
            new ComparaisonModeles(new CalculScores()), parametres);

    /** Deux portefeuilles où les neuf questions ont un objet : 18 questions. */
    static Map<String, FichePositions> portefeuillesDuBanc() {
        Map<String, FichePositions> p = new LinkedHashMap<>();
        p.put("P1", IA.fiche());
        p.put("P2", FichePositions.depuis(new Portefeuille(List.of(new Position(1, Marche.WTI, 30_000), new Position(2, Marche.CL, -20))),
                Marche.PRIX));
        return p;
    }

    static ReponseIA reponse(double valeur) {
        return new ReponseIA("calcul", valeur, 1200, 10, "{}", 1000, 200);
    }

    static double juste(FichePositions fiche, String enonce) {
        for (QuestionFermee q : QuestionFermee.values()) {
            if (q.applicable(fiche) && q.enonce(fiche).equals(enonce)) {
                return q.reference(fiche);
            }
        }
        throw new IllegalArgumentException(enonce);
    }

    LancementComparaison lancer(List<String> modeles, int questions, double plafond) {
        return comparaison.lancer(modeles, questions, plafond, x -> { });
    }

    // ------------------------------------------------------------------ estimation, avant tout appel

    @Test
    void estimationPrudenteAvantToutAppel() {
        List<EstimationCout> e = comparaison.estimer(List.of("modele-a", "modele-b", "perso"), 45);
        assertTrue(envois.isEmpty());
        EstimationCout a = e.get(0);
        assertEquals(18, a.restants());
        assertEquals(18, a.aPoser());
        assertFalse(a.mesuree());
        assertEquals(18 * (ModeleIA.ENTREE_ESTIMEE * 1.0 + 400 * 2.0) / 1e6, a.cout(), 1e-12);
        assertEquals(ModeleIA.SORTIE_ESTIMEE_RAISONNEMENT, e.get(1).sortieParQuestion());   // modele-b raisonne
        assertEquals(0.60, e.get(2).modele().prixSortie());                                 // hors catalogue : tarif des paramètres
        assertEquals(9, comparaison.estimer(List.of("modele-a"), 9).get(0).aPoser());
    }

    @Test
    void estimationMesureeApresUnPassage() {
        lancer(List.of("modele-a"), 9, 1.0);
        EstimationCout a = comparaison.estimer(List.of("modele-a"), 45).get(0);
        assertTrue(a.mesuree());
        assertEquals(9, a.restants());
        assertEquals(1000, a.entreeParQuestion(), 1e-12);
        assertEquals(200, a.sortieParQuestion(), 1e-12);
        assertEquals(9 * 0.0014, a.cout(), 1e-12);
    }

    // ------------------------------------------------------------------ lancement

    @Test
    void deuxModelesComparesSansToucherAuxParametres() {
        String avant = parametres.lire().modeleIA();
        List<Double> avancement = new ArrayList<>();
        LancementComparaison bilan = comparaison.lancer(List.of("modele-a", "modele-b"), 45, 1.0, avancement::add);

        assertEquals(36, bilan.posees());
        assertEquals(18 * 0.0014 + 18 * 0.0013, bilan.depense(), 1e-12);
        assertFalse(bilan.plafondAtteint());
        assertEquals(1.0, avancement.get(avancement.size() - 1));
        assertEquals(avant, parametres.lire().modeleIA());
        ResultatComparaison r = bilan.resultat();
        assertEquals(List.of("modele-a", "modele-b"), r.classement().stream().map(ResultatComparaison.LigneModele::nom).toList());
        assertEquals(18, r.classement().get(0).resultat().total().justes());
        assertEquals(0, r.classement().get(1).resultat().total().justes());
        assertTrue(r.paires().get(0).significative());
        assertEquals(r.classement().get(0).cout(), comparaison.comparer().classement().get(0).cout(), 1e-12);
    }

    @Test
    void uneQuestionDejaRepondueNEstJamaisReposee() {
        lancer(List.of("modele-a"), 45, 1.0);
        LancementComparaison second = lancer(List.of("modele-a"), 45, 1.0);
        assertEquals(18, envois.get("modele-a"));
        assertEquals(0, second.posees());
        assertEquals(0, comparaison.estimer(List.of("modele-a"), 45).get(0).restants());
    }

    @Test
    void unEchantillonDeNeufQuestionsCouvreChaqueQuestion() {
        lancer(List.of("modele-a"), 9, 1.0);
        List<EchangeIA> poses = depotIA.echanges("banc-test", "modele-a");
        assertEquals(9, poses.size());
        assertEquals(EnumSet.copyOf(QuestionFermee.valeurs(QuestionFermee.Famille.CALCUL)), poses.stream().map(EchangeIA::questionFermee)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(QuestionFermee.class))));
        lancer(List.of("modele-a"), 9, 1.0);                     // le reste, plus tard
        assertEquals(18, depotIA.echanges("banc-test", "modele-a").stream().map(EchangeIA::questionId).distinct().count());
    }

    @Test
    void lePlafondDeDepenseArreteLePassage() {
        LancementComparaison bilan = lancer(List.of("modele-a", "modele-b"), 45, 0.003);
        assertEquals(3, bilan.posees());                          // 0,0014 $ par question : 0,0042 $ > 0,003 $
        assertTrue(bilan.plafondAtteint());
        assertTrue(bilan.depense() < 0.003 + 0.0014);
        assertFalse(envois.containsKey("modele-b"));
        assertTrue(bilan.remarques().get(bilan.remarques().size() - 1).contains("Plafond"));
    }

    /** Une réponse hors format a pu être facturée : elle compte au prix estimé, et la dépense maximum la voit. */
    @Test
    void lesReponsesRateesComptentDansLaDepense() {
        double prix = ModeleIA.horsCatalogue("illisible", 0.60).coutEstimeParQuestion();
        LancementComparaison bilan = lancer(List.of("illisible"), 45, 5.5 * prix);
        assertEquals(6, envois.get("illisible"));                 // et non 18 : sans ce compte, le plafond ne voyait rien
        assertTrue(bilan.plafondAtteint());
        assertEquals(6 * prix, bilan.depense(), 1e-12);
        assertTrue(bilan.remarques().get(0).startsWith("6 question(s) sans réponse exploitable"));
    }

    @Test
    void unModeleInconnuEstEcarteEtLeSuivantContinue() {
        LancementComparaison bilan = lancer(List.of("inconnu", "modele-a"), 45, 1.0);
        assertEquals(1, envois.get("inconnu"));                   // dès la première question
        assertEquals(18, envois.get("modele-a"));
        assertTrue(bilan.remarques().get(0).startsWith("inconnu écarté"));
        assertEquals(List.of("modele-a"), bilan.resultat().classement().stream().map(ResultatComparaison.LigneModele::nom).toList());
    }

    @Test
    void sansCreditToutSArrete() {
        ExceptionMetier arret = assertThrows(ExceptionMetier.class, () -> lancer(List.of("sans-credit", "modele-a"), 45, 1.0));
        assertEquals("CREDIT_IA", arret.getCode());
        assertEquals(1, envois.get("sans-credit"));
        assertFalse(envois.containsKey("modele-a"));
    }

    @Test
    void budgetDeJetonsParModele() {
        Parametres p = parametres.lire();
        parametres.enregistrer(new Parametres(p.confiance(), p.horizonJours(),
                p.fenetreRisqueJours(), p.frequenceCouverture(), p.fenetreCouvertureSemaines(), p.modeleIA(),
                p.tarifMillionJetons(), 2400));
        LancementComparaison bilan = lancer(List.of("modele-a", "modele-b"), 45, 1.0);
        assertEquals(4, bilan.posees());                          // 1 200 jetons par question : deux par modèle
        assertEquals(2, bilan.remarques().size());
    }

    @Test
    void demandesInvalides() {
        assertEquals("AUCUN_MODELE", assertThrows(ExceptionMetier.class, () -> lancer(List.of(" "), 45, 1.0)).getCode());
        assertEquals("PLAFOND_INVALIDE", assertThrows(ExceptionMetier.class, () -> lancer(List.of("modele-a"), 45, 0)).getCode());
        assertEquals("QUESTIONS_INVALIDES", assertThrows(ExceptionMetier.class, () -> lancer(List.of("modele-a"), 0, 1)).getCode());
        assertTrue(envois.isEmpty());
    }

    @Test
    void lesResultatsNeSeMelangentPasEntrePrompts() {
        lancer(List.of("modele-a"), 45, 1.0);
        assertEquals(1, comparaison.comparer().classement().size());
        depotIA.versionPrompt = "v-suivante";
        assertTrue(comparaison.comparer().vide());
        assertEquals(18, comparaison.estimer(List.of("modele-a"), 45).get(0).restants());
    }

    @Test
    void modelesProposesEtExport() {
        lancer(List.of("perso"), 1, 1.0);
        List<String> noms = comparaison.modelesProposes().stream().map(ModeleIA::nom).toList();
        assertEquals(List.of("gpt-4o-mini", "modele-a", "modele-b", "perso"), noms);   // catalogue, puis déjà passés
        assertEquals(1, comparaison.exporter(Path.of("data")).size());
        assertEquals(1, depotIA.derniereComparaison.classement().size());
    }

    // ------------------------------------------------------------------ choix du modèle de l'analyste

    @Test
    void changerDeModeleChangeAussiLeTarif() {
        ModeleIA b = analyste.changerModele(" modele-b ");
        assertEquals("modele-b", parametres.lire().modeleIA());
        assertEquals(4.0, parametres.lire().tarifMillionJetons());
        assertEquals(0.5, b.prixEntree());
        analyste.changerModele("perso");                          // hors catalogue : le tarif ne change pas
        assertEquals("perso", analyste.modeleActif().nom());
        assertEquals(4.0, parametres.lire().tarifMillionJetons());
        assertEquals("PARAMETRES_INVALIDES", assertThrows(ExceptionMetier.class, () -> analyste.changerModele(" ")).getCode());
    }

    @Test
    void reponsesDesAutresModelesSurLesMemesPositions() {
        portefeuilles.ajouter(Marche.WTI, 50_000);
        portefeuilles.ajouter(Marche.CL, -40);
        analyste.poser(QuestionFermee.EXPOSITION_NETTE);           // gpt-4o-mini, modèle par défaut
        analyste.changerModele("modele-b");
        analyste.poser(QuestionFermee.EXPOSITION_NETTE);

        Map<QuestionFermee, Map<String, EchangeIA>> autres = analyste.reponsesDesAutresModeles(analyste.fiche());
        assertEquals(List.of("gpt-4o-mini"), List.copyOf(autres.get(QuestionFermee.EXPOSITION_NETTE).keySet()));
        assertEquals(1, analyste.reponsesConservees(analyste.fiche()).size());     // celle de modele-b
        assertEquals("modele-b", analyste.reponsesConservees(analyste.fiche()).get(QuestionFermee.EXPOSITION_NETTE).modele());
    }

    @Test
    void consommationAuxTarifsDeChaqueModele() {
        lancer(List.of("modele-a", "modele-b"), 2, 1.0);
        assertEquals(2 * 0.0014 + 2 * 0.0013, analyste.consommation().cout(), 1e-12);
        assertEquals(4, analyste.consommation().echanges());
    }
}
