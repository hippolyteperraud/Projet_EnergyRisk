package fr.insa.energyrisk.modele.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.doubles.DepotIAMemoire;
import fr.insa.energyrisk.doubles.DepotMarcheMemoire;
import fr.insa.energyrisk.doubles.DepotPortefeuilleMemoire;
import fr.insa.energyrisk.doubles.IA;
import fr.insa.energyrisk.doubles.Marche;
import fr.insa.energyrisk.doubles.Synthetique;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CalculScores;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.ia.StatutVerification;
import fr.insa.energyrisk.modele.domaine.ia.Verificateur;
import fr.insa.energyrisk.modele.domaine.port.ModeleLangage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Analyste IA et banc d'essai sur des doubles : le modèle simulé répond juste à toute question, sauf « faux »,
 * qui ajoute 10 % à chaque réponse.
 */
class ServicesJ6Test {

    final DepotMarcheMemoire marche = Synthetique.depot();
    final DepotPortefeuilleMemoire portefeuilles = new DepotPortefeuilleMemoire();
    final ServiceParametres parametres = new ServiceParametres(portefeuilles);
    final BancEssai banc = BancEssai.complet("banc-test", Map.of("P1", IA.fiche()));
    final DepotIAMemoire depotIA = new DepotIAMemoire(banc);
    final IA.ModeleScripte modele = new IA.ModeleScripte(ServicesJ6Test::juste);
    final ServiceAnalysteIA analyste = analyste(modele);
    final ServiceBancEssai bancEssai = new ServiceBancEssai(depotIA, analyste, new CalculScores(), parametres);

    /** Retrouve la question d'après son énoncé, et donne sa bonne réponse. */
    static ReponseIA juste(FichePositions fiche, String enonce) {
        for (QuestionFermee q : QuestionFermee.values()) {
            if (q.applicable(fiche) && q.enonce(fiche).equals(enonce)) {
                return IA.reponse(q.reference(fiche));
            }
        }
        throw new IllegalArgumentException(enonce);
    }

    ServiceAnalysteIA analyste(ModeleLangage leModele) {
        return new ServiceAnalysteIA(marche, portefeuilles, depotIA, leModele, new Verificateur(), parametres);
    }

    ServiceBancEssai bancAvec(ModeleLangage leModele) {
        return new ServiceBancEssai(depotIA, analyste(leModele), new CalculScores(), parametres);
    }

    void portefeuilleDeDemonstration() {
        portefeuilles.ajouter(Marche.WTI, 50_000);
        portefeuilles.ajouter(Marche.CL, -40);
    }

    // ------------------------------------------------------------------ analyste

    @Test
    void reponseVerifieeEtEchangeEnregistre() {
        portefeuilleDeDemonstration();
        EchangeIA e = analyste.poser(QuestionFermee.EXPOSITION_NETTE);

        assertEquals(StatutVerification.JUSTE, e.verification().statut());
        assertEquals(800_000, e.verification().reference(), 1e-6);
        assertEquals(1, modele.envois);
        assertEquals(QuestionFermee.EXPOSITION_NETTE.enonce(e.fiche()), modele.questions.get(0));
        assertEquals(1, depotIA.echanges.size());
        EchangeIA enregistre = depotIA.echanges.get(0);
        assertEquals("v-test", enregistre.versionPrompt());
        assertEquals(Parametres.parDefaut().modeleIA(), enregistre.modele());
        assertNull(enregistre.versionBanc());
        assertEquals(1, e.id());
        assertEquals(2, modele.fiches.get(0).lignes().size());
    }

    @Test
    void uneReponseFausseEstDiteFausse() {
        portefeuilleDeDemonstration();
        ServiceAnalysteIA fauxModele = analyste(new IA.ModeleScripte((f, q) -> IA.reponse(juste(f, q).valeur() * 1.1)));
        EchangeIA e = fauxModele.poser(QuestionFermee.EXPOSITION_NETTE);
        assertEquals(StatutVerification.FAUX, e.verification().statut());
        assertEquals(880_000, e.verification().valeurIA(), 1e-6);
        assertEquals(800_000, e.verification().reference(), 1e-6);
    }

    @Test
    void uneReponseAUneAutreQuestionEstFausse() {
        portefeuilleDeDemonstration();
        ServiceAnalysteIA toujoursPhysique = analyste(new IA.ModeleScripte((f, q) -> IA.reponse(f.physique())));
        assertEquals(StatutVerification.JUSTE, toujoursPhysique.poser(QuestionFermee.EXPOSITION_PHYSIQUE).verification().statut());
        assertEquals(StatutVerification.FAUX, toujoursPhysique.poser(QuestionFermee.EXPOSITION_NETTE).verification().statut());
        assertEquals(StatutVerification.FAUX, toujoursPhysique.poser(QuestionFermee.CHOC_UNIFORME).verification().statut());
    }

    @Test
    void erreurOrdinaireEnregistreeEtRenduePasEnException() {
        portefeuilleDeDemonstration();
        ServiceAnalysteIA enPanne = analyste(new IA.ModeleScripte((f, q) -> {
            throw new ExceptionMetier("IA_INDISPONIBLE", "Service d'IA indisponible.");
        }));
        EchangeIA e = enPanne.poser(QuestionFermee.EXPOSITION_NETTE);
        assertFalse(e.reussi());
        assertEquals("Service d'IA indisponible.", e.erreur());
        assertEquals(1, depotIA.echanges.size());
        assertNull(e.verification());
    }

    @Test
    void erreurBloquanteEnregistreePuisLevee() {
        portefeuilleDeDemonstration();
        ServiceAnalysteIA sansCle = analyste(new IA.ModeleScripte((f, q) -> {
            throw new ExceptionMetier("CLE_IA_ABSENTE", "Clé absente.");
        }));
        assertEquals("CLE_IA_ABSENTE", assertThrows(ExceptionMetier.class,
                () -> sansCle.poser(QuestionFermee.EXPOSITION_NETTE)).getCode());
        assertEquals("Clé absente.", depotIA.echanges.get(0).erreur());
    }

    @Test
    void portefeuilleVideOuQuestionSansObjetAucunAppel() {
        assertEquals("PORTEFEUILLE_VIDE", assertThrows(ExceptionMetier.class,
                () -> analyste.poser(QuestionFermee.EXPOSITION_NETTE)).getCode());
        portefeuilles.ajouter(Marche.WTI, 50_000);
        assertEquals("QUESTION_SANS_OBJET", assertThrows(ExceptionMetier.class,
                () -> analyste.poser(QuestionFermee.EXPOSITION_CONTRATS)).getCode());
        assertEquals(0, modele.envois);
        assertTrue(depotIA.echanges.isEmpty());
    }

    @Test
    void poserToutesSauteLesQuestionsSansObjet() {
        portefeuilles.ajouter(Marche.WTI, 50_000);
        portefeuilles.ajouter(Marche.KEROSENE, 1_000_000);
        List<Double> avancement = new ArrayList<>();
        List<EchangeIA> echanges = analyste.poserToutes(avancement::add);
        assertEquals(5, echanges.size());   // sans contrat : ni couverture, ni part compensée, ni choc différencié, ni contrats
        assertEquals(1.0, avancement.get(avancement.size() - 1));
        assertTrue(echanges.stream().allMatch(e -> e.verification().statut() == StatutVerification.JUSTE));
    }

    @Test
    void reponsesConserveesTantQueLesPositionsNeChangentPas() {
        portefeuilleDeDemonstration();
        analyste.poser(QuestionFermee.EXPOSITION_NETTE);
        analyste.poser(QuestionFermee.EXPOSITION_NETTE);
        int envois = modele.envois;

        Map<QuestionFermee, EchangeIA> reponses = analyste.reponsesConservees(analyste.fiche());
        assertEquals(1, reponses.size());
        assertEquals(2, reponses.get(QuestionFermee.EXPOSITION_NETTE).id());     // la plus récente
        assertEquals(envois, modele.envois);

        portefeuilles.ajouter(Marche.KEROSENE, 1000);
        assertTrue(analyste.reponsesConservees(analyste.fiche()).isEmpty());     // autres positions : autres réponses
    }

    @Test
    void consommationCumulee() {
        portefeuilleDeDemonstration();
        analyste.poser(QuestionFermee.EXPOSITION_NETTE);
        analyste.poser(QuestionFermee.EXPOSITION_BRUTE);
        var c = analyste.consommation();
        assertEquals(2, c.echanges());
        assertEquals(2000, c.jetons());
        assertEquals(2000 / 1e6 * 0.60, c.cout(), 1e-12);
    }

    // ------------------------------------------------------------------ banc d'essai

    @Test
    void bancDEssaiCompletEtScores() {
        assertEquals(9, bancEssai.restants());
        assertEquals(9 * 1_500 / 1e6 * 0.60, bancEssai.estimerCout(), 1e-12);
        List<Double> avancement = new ArrayList<>();
        ResultatBanc r = bancEssai.lancer(avancement::add);

        assertEquals(9, depotIA.echanges.size());
        assertEquals(1.0, avancement.get(avancement.size() - 1));
        assertEquals(9, r.total().questions());
        assertEquals(9, r.total().justes());
        assertEquals(1.0, r.total().taux());
        assertEquals(9000, r.jetons());
        assertEquals(9000 / 1e6 * 0.60, r.cout(), 1e-12);
        assertEquals(0, bancEssai.restants());
        assertEquals(0, bancEssai.estimerCout());
    }

    @Test
    void leBancNeSePasseQuUneFois() {
        bancEssai.lancer(x -> { });
        int envois = modele.envois;
        List<Double> avancement = new ArrayList<>();
        ResultatBanc r = bancEssai.lancer(avancement::add);          // second passage : aucun appel à l'IA
        assertEquals(envois, modele.envois);
        assertEquals(9, depotIA.echanges.size());
        assertEquals(List.of(1.0), avancement);
        assertEquals(9, r.total().justes());
    }

    @Test
    void leBancReprendLesQuestionsSansReponse() {
        IA.ModeleScripte sansCredit = new IA.ModeleScripte((f, q) -> {
            throw new ExceptionMetier("CREDIT_IA", "Plus de crédit.");
        });
        assertThrows(ExceptionMetier.class, () -> bancAvec(sansCredit).lancer(x -> { }));
        assertEquals(9, bancEssai.restants());                      // l'échange refusé n'est pas une réponse
        ResultatBanc avant = bancEssai.recalculer();
        assertEquals(9, avant.total().sansReponse());
        bancEssai.lancer(x -> { });
        assertEquals(0, bancEssai.restants());
        assertEquals(9, bancEssai.recalculer().total().justes());   // dernier échange de chaque question
    }

    @Test
    void creditEpuiseArreteLeBancDesLaPremiereQuestion() {
        IA.ModeleScripte sansCredit = new IA.ModeleScripte((f, q) -> {
            throw new ExceptionMetier("CREDIT_IA", "Plus de crédit.");
        });
        ExceptionMetier arret = assertThrows(ExceptionMetier.class, () -> bancAvec(sansCredit).lancer(x -> { }));
        assertEquals("CREDIT_IA", arret.getCode());
        assertEquals(1, sansCredit.envois);
        assertEquals("Plus de crédit.", depotIA.echanges.get(0).erreur());
    }

    @Test
    void erreurOrdinaireNArretePasLeBancEtResteAuDenominateur() {
        IA.ModeleScripte enPanne = new IA.ModeleScripte((f, q) -> {
            throw new ExceptionMetier("IA_INDISPONIBLE", "Service d'IA indisponible.");
        });
        ResultatBanc r = bancAvec(enPanne).lancer(x -> { });
        assertEquals(9, depotIA.echanges.size());
        assertEquals(9, r.total().questions());
        assertEquals(9, r.total().sansReponse());
        assertEquals(0, r.total().taux());
    }

    @Test
    void budgetDeJetonsAtteintArreteLeBanc() {
        Parametres p = Parametres.parDefaut();
        parametres.enregistrer(new Parametres(p.confiance(), p.horizonJours(), p.fenetreRisqueJours(),
                p.frequenceCouverture(), p.fenetreCouvertureSemaines(), p.modeleIA(), p.tarifMillionJetons(), 2000));
        ResultatBanc r = bancEssai.lancer(x -> { });
        assertEquals(2, depotIA.echanges.size());                   // 1 000 puis 2 000 jetons : budget atteint
        assertEquals(7, r.total().sansReponse());                   // les questions non posées comptent comme ratées
    }

    @Test
    void recalculSansNouvelAppel() {
        bancEssai.lancer(x -> { });
        int apres = modele.envois;
        ResultatBanc r = bancEssai.recalculer();
        assertEquals(apres, modele.envois);                         // aucun appel au modèle
        assertNotNull(bancEssai.exporter(Path.of("data")));
        assertEquals(r.total(), depotIA.dernierExport.total());
    }

    @Test
    void lesResultatsNeSeMelangentPasEntrePrompts() {
        bancEssai.lancer(x -> { });
        assertEquals(0, bancEssai.restants());
        depotIA.versionPrompt = "v-suivante";
        assertEquals(9, bancEssai.restants());
        assertEquals(9, bancEssai.recalculer().total().sansReponse());
    }
}
