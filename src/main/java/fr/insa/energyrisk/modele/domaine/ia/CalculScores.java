package fr.insa.energyrisk.modele.domaine.ia;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Scores du banc d'essai, recalculés à partir des échanges enregistrés, sans nouvel appel à l'IA. On part des
 * questions du banc, pas des réponses reçues : une question sans réponse reste au dénominateur. Pour chaque question,
 * seul l'échange le plus récent compte.
 */
public class CalculScores {

    public static final String GENERAL = "Général";
    public static final String PAR_QUESTION = "Question";
    public static final String PAR_NIVEAU = "Niveau";
    public static final String PAR_PORTEFEUILLE = "Portefeuille";

    public ResultatBanc calculer(List<EchangeIA> echanges, BancEssai banc, double tarifMillionJetons) {
        Map<String, EchangeIA> derniers = new LinkedHashMap<>();
        echanges.stream().sorted(Comparator.comparing(EchangeIA::date).thenComparingLong(EchangeIA::id))
                .forEach(e -> derniers.put(e.questionId(), e));

        Map<String, Compteur> compteurs = new LinkedHashMap<>();
        // les questions de ce banc, dans l'ordre des questions fermées : calcul ou raisonnement
        banc.questions().stream().map(QuestionBanc::question).distinct().sorted()
                .forEach(q -> compteurs.put(PAR_QUESTION + "|" + q.libelle(), new Compteur()));
        List<ResultatBanc.Detail> details = new ArrayList<>();
        Compteur general = new Compteur();
        long jetons = 0;
        long duree = 0;
        for (QuestionBanc q : banc.questions()) {
            EchangeIA e = derniers.get(q.id());
            ResultatBanc.Detail detail = new ResultatBanc.Detail(q, q.question().reference(q.fiche()), e);
            details.add(detail);
            if (e != null) {
                jetons += e.jetons();
                duree += e.dureeMs();
            }
            general.compter(detail);
            compteurs.get(PAR_QUESTION + "|" + q.question().libelle()).compter(detail);
            compteurs.computeIfAbsent(PAR_NIVEAU + "|" + q.question().niveau(), k -> new Compteur()).compter(detail);
            compteurs.computeIfAbsent(PAR_PORTEFEUILLE + "|" + q.portefeuille() + " (" + q.fiche().lignes().size() + " positions)",
                    k -> new Compteur()).compter(detail);
        }
        List<ScoreBanc> scores = new ArrayList<>();
        compteurs.forEach((cle, c) -> {
            String[] parties = cle.split("\\|");
            scores.add(c.score(parties[0], parties[1]));
        });
        scores.sort(Comparator.comparingInt(CalculScores::ordreGroupe));
        return new ResultatBanc(general.score(GENERAL, "Toutes les questions"), scores, details, jetons,
                jetons / 1_000_000.0 * tarifMillionJetons, duree);
    }

    private static int ordreGroupe(ScoreBanc s) {
        return s.groupe().equals(PAR_NIVEAU) ? 0 : s.groupe().equals(PAR_QUESTION) ? 1 : 2;
    }

    private static final class Compteur {

        private int questions;
        private int justes;
        private int approchees;
        private int fausses;
        private int sansReponse;

        void compter(ResultatBanc.Detail d) {
            questions++;
            if (!d.repondue()) {
                sansReponse++;
                return;
            }
            switch (d.statut()) {
                case JUSTE -> justes++;
                case APPROCHE -> approchees++;
                case FAUX -> fausses++;
            }
        }

        ScoreBanc score(String groupe, String libelle) {
            return new ScoreBanc(groupe, libelle, questions, justes, approchees, fausses, sansReponse);
        }
    }
}
