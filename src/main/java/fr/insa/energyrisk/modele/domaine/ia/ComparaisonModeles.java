package fr.insa.energyrisk.modele.domaine.ia;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Compare plusieurs modèles passés sur le même banc avec le même prompt, à partir de leurs seuls échanges enregistrés :
 * aucun appel à l'IA. Les scores de chaque modèle sont ceux du banc d'essai ({@link CalculScores}) ; un modèle sans
 * aucune réponse n'est pas classé. Classement prudent : par la borne basse de l'intervalle à 95 % du taux de justes,
 * un modèle ne passe devant que si son avance ne tient pas au petit nombre de questions posées.
 */
public class ComparaisonModeles {

    private final CalculScores scores;

    public ComparaisonModeles(CalculScores scores) {
        this.scores = scores;
    }

    /** {@code echanges} : pour chaque modèle, ses échanges de ce banc et de ce prompt, déjà revérifiés. */
    public ResultatComparaison comparer(BancEssai banc, String versionPrompt, Map<ModeleIA, List<EchangeIA>> echanges) {
        List<ResultatComparaison.LigneModele> lignes = new ArrayList<>();
        echanges.forEach((modele, liste) -> {
            ResultatComparaison.LigneModele ligne = ligne(modele, scores.calculer(liste, banc, modele.prixSortie()));
            if (ligne.repondues() > 0) {
                lignes.add(ligne);
            }
        });
        lignes.sort(Comparator.comparingDouble((ResultatComparaison.LigneModele l) -> -l.icBas())
                .thenComparingDouble(l -> -l.tauxPosees())
                .thenComparingInt(l -> -l.resultat().total().approchees())
                .thenComparingDouble(ResultatComparaison.LigneModele::coutMilleQuestions)
                .thenComparing(ResultatComparaison.LigneModele::nom));

        List<ResultatComparaison.LigneQuestion> questions = new ArrayList<>();
        for (int i = 0; i < banc.questions().size(); i++) {
            QuestionBanc q = banc.questions().get(i);
            Map<String, ResultatBanc.Detail> parModele = new LinkedHashMap<>();
            for (ResultatComparaison.LigneModele l : lignes) {
                parModele.put(l.nom(), l.resultat().details().get(i));
            }
            questions.add(new ResultatComparaison.LigneQuestion(q, q.question().reference(q.fiche()), parModele));
        }
        return new ResultatComparaison(banc.version(), versionPrompt, banc.questions().size(), lignes, questions,
                paires(lignes, banc.questions().size()), croiser(questions, lignes));
    }

    private static ResultatComparaison.LigneModele ligne(ModeleIA modele, ResultatBanc r) {
        Map<DiagnosticErreur.Type, Integer> erreurs = new EnumMap<>(DiagnosticErreur.Type.class);
        double cout = 0;
        long duree = 0;
        long sortie = 0;
        int posees = 0;
        int repondues = 0;
        int detaillees = 0;
        for (ResultatBanc.Detail d : r.details()) {
            if (d.echange() != null) {
                posees++;
                cout += modele.cout(d.echange().reponse());
            }
            if (!d.repondue()) {
                continue;
            }
            repondues++;
            duree += d.echange().dureeMs();
            if (d.echange().reponse().detaillee()) {
                detaillees++;
                sortie += d.echange().reponse().jetonsSortie();
            }
            DiagnosticErreur diagnostic = d.diagnostic();
            if (diagnostic != null) {
                erreurs.merge(diagnostic.type(), 1, Integer::sum);
            }
        }
        double[] ic = StatistiquesIA.wilson(r.total().justes(), posees);
        return new ResultatComparaison.LigneModele(modele, r, cout, ic[0], ic[1], erreurs,
                repondues == 0 ? Double.NaN : (double) duree / repondues, detaillees == 0 ? Double.NaN : (double) sortie / detaillees);
    }

    /** Chaque paire de modèles, dans l'ordre du classement, sur les questions posées aux deux : justes pour un seul. */
    private static List<ResultatComparaison.Paire> paires(List<ResultatComparaison.LigneModele> lignes, int questions) {
        List<ResultatComparaison.Paire> paires = new ArrayList<>();
        for (int a = 0; a < lignes.size(); a++) {
            for (int b = a + 1; b < lignes.size(); b++) {
                int communes = 0;
                int seulA = 0;
                int seulB = 0;
                for (int i = 0; i < questions; i++) {
                    ResultatBanc.Detail da = lignes.get(a).resultat().details().get(i);
                    ResultatBanc.Detail db = lignes.get(b).resultat().details().get(i);
                    if (da.echange() == null || db.echange() == null) {
                        continue;
                    }
                    communes++;
                    seulA += juste(da) && !juste(db) ? 1 : 0;
                    seulB += juste(db) && !juste(da) ? 1 : 0;
                }
                paires.add(new ResultatComparaison.Paire(lignes.get(a).nom(), lignes.get(b).nom(), communes, seulA, seulB,
                        StatistiquesIA.mcNemar(seulA, seulB)));
            }
        }
        return paires;
    }

    private static ResultatComparaison.Croisement croiser(List<ResultatComparaison.LigneQuestion> questions,
                                                          List<ResultatComparaison.LigneModele> lignes) {
        int posees = 0;
        int unanimes = 0;
        int unanimesJustes = 0;
        int voteJustes = 0;
        int sansMajorite = 0;
        int oracle = 0;
        Map<String, Integer> justesParModele = new LinkedHashMap<>();
        for (ResultatComparaison.LigneQuestion q : questions) {
            List<ResultatBanc.Detail> reponses = q.parModele().values().stream().filter(ResultatBanc.Detail::repondue).toList();
            if (reponses.size() < 2) {
                continue;
            }
            posees++;
            QuestionFermee.Unite unite = q.question().question().unite();
            ResultatBanc.Detail majorite = null;
            int voix = 0;
            for (ResultatBanc.Detail d : reponses) {
                int accord = (int) reponses.stream().filter(autre -> memeReponse(unite, valeur(d), valeur(autre))).count();
                if (accord > voix) {
                    voix = accord;
                    majorite = d;
                }
            }
            if (voix == reponses.size()) {
                unanimes++;
                unanimesJustes += juste(majorite) ? 1 : 0;
            }
            if (2 * voix > reponses.size()) {
                voteJustes += juste(majorite) ? 1 : 0;
            } else {
                sansMajorite++;
            }
            oracle += reponses.stream().anyMatch(ComparaisonModeles::juste) ? 1 : 0;
            q.parModele().forEach((nom, d) -> justesParModele.merge(nom, d.repondue() && juste(d) ? 1 : 0, Integer::sum));
        }
        String meilleur = "";
        int meilleurSeul = 0;
        for (ResultatComparaison.LigneModele l : lignes) {
            int justes = justesParModele.getOrDefault(l.nom(), 0);
            if (justes > meilleurSeul) {
                meilleurSeul = justes;
                meilleur = l.nom();
            }
        }
        return new ResultatComparaison.Croisement(posees, unanimes, unanimesJustes, voteJustes, sansMajorite, oracle,
                meilleurSeul, meilleur);
    }

    private static boolean juste(ResultatBanc.Detail d) {
        return d.repondue() && d.statut() == StatutVerification.JUSTE;
    }

    private static double valeur(ResultatBanc.Detail d) {
        return d.echange().verification().valeurIA();
    }

    /** Même réponse, avec la tolérance d'une réponse juste : au centime, à 0,01 point, au contrat exact. */
    static boolean memeReponse(QuestionFermee.Unite unite, double a, double b) {
        double ecart = Math.abs(a - b);
        return switch (unite) {
            case DOLLARS -> ecart <= Verificateur.TOLERANCE_CENTIME + 1e-6;
            case FRACTION -> ecart <= Verificateur.TOLERANCE_FRACTION + 1e-9;
            case CONTRATS, CHOIX -> ecart <= 1e-9;
        };
    }
}
