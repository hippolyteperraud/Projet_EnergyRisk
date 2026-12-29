package fr.insa.energyrisk.modele.domaine.ia;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Plusieurs modèles sur le même banc et le même prompt : classement, chaque question pour chaque modèle, écarts
 * significatifs entre deux modèles et lecture croisée des réponses. Tout est calculé à partir des échanges enregistrés.
 */
public record ResultatComparaison(String versionBanc, String versionPrompt, int questionsBanc, List<LigneModele> classement,
                                  List<LigneQuestion> questions, List<Paire> paires, Croisement croisement) {

    public ResultatComparaison {
        classement = List.copyOf(classement);
        questions = List.copyOf(questions);
        paires = List.copyOf(paires);
    }

    public boolean vide() {
        return classement.isEmpty();
    }

    /**
     * Un modèle : ses scores au banc, son coût réel, ses types d'erreurs, et l'intervalle à 95 % de son taux de justes
     * sur les questions qui lui ont été posées. Une question posée sans réponse (erreur, format) compte comme ratée ;
     * une question pas encore posée (passage partiel) n'entre pas dans le taux : l'intervalle, plus large, le dit.
     */
    public record LigneModele(ModeleIA modele, ResultatBanc resultat, double cout, double icBas, double icHaut,
                              Map<DiagnosticErreur.Type, Integer> erreurs, double dureeMoyenneMs, double sortieMoyenne) {

        public LigneModele {
            erreurs = Map.copyOf(erreurs);
        }

        public String nom() {
            return modele.nom();
        }

        /** Questions répondues, justes ou non. */
        public int repondues() {
            ScoreBanc t = resultat.total();
            return t.questions() - t.sansReponse();
        }

        /** Questions posées à ce modèle, avec ou sans réponse. */
        public int posees() {
            return (int) resultat.details().stream().filter(d -> d.echange() != null).count();
        }

        /** Questions posées restées sans réponse : erreur du service, réponse hors format, refus. */
        public int enErreur() {
            return posees() - repondues();
        }

        /** Tout le banc a été posé à ce modèle. */
        public boolean complet() {
            return posees() == resultat.total().questions();
        }

        /** Part des questions posées répondues juste ; NaN si aucune n'a été posée. */
        public double tauxPosees() {
            return taux(resultat.details());
        }

        /** Même part, sur les questions posées de ce niveau (1 à 3) ; NaN si aucune. */
        public double tauxNiveau(int niveau) {
            return taux(resultat.details().stream().filter(d -> d.question().question().niveau() == niveau).toList());
        }

        private static double taux(List<ResultatBanc.Detail> details) {
            long posees = details.stream().filter(d -> d.echange() != null).count();
            long justes = details.stream().filter(d -> d.statut() == StatutVerification.JUSTE).count();
            return posees == 0 ? Double.NaN : (double) justes / posees;
        }

        /** Dollars dépensés par réponse juste ; infini sans aucune réponse juste. */
        public double coutParJuste() {
            int justes = resultat.total().justes();
            return justes == 0 ? Double.POSITIVE_INFINITY : cout / justes;
        }

        /** Coût ramené à 1 000 questions posées : comparable entre passages complets et partiels ; NaN si aucune. */
        public double coutMilleQuestions() {
            int posees = posees();
            return posees == 0 ? Double.NaN : cout / posees * 1000;
        }

        public int erreurs(DiagnosticErreur.Type type) {
            return erreurs.getOrDefault(type, 0);
        }
    }

    /** Une question du banc : sa bonne réponse et, pour chaque modèle (dans l'ordre du classement), son détail. */
    public record LigneQuestion(QuestionBanc question, double reference, Map<String, ResultatBanc.Detail> parModele) {

        public LigneQuestion {
            parModele = Collections.unmodifiableMap(new LinkedHashMap<>(parModele));
        }

        public long justes() {
            return parModele.values().stream().filter(d -> d.statut() == StatutVerification.JUSTE).count();
        }
    }

    /**
     * Deux modèles sur les questions posées à l'un et à l'autre ({@code communes}) : questions justes pour l'un
     * seulement, et p-valeur du test exact de McNemar. Au-dessus de 5 %, l'écart peut tenir au hasard des questions.
     */
    public record Paire(String modeleA, String modeleB, int communes, int seulA, int seulB, double pValeur) {

        public boolean significative() {
            return pValeur < StatistiquesIA.SEUIL;
        }
    }

    /**
     * Lecture croisée, sur les questions répondues par au moins deux modèles. Unanimité : tous donnent la même réponse
     * (au centime, à 0,01 point, au contrat près) ; utile quand on ne connaît pas la bonne réponse : l'accord est-il un
     * signe de justesse ? Vote : la réponse de la majorité stricte des modèles ; oracle : au moins un modèle a juste.
     */
    public record Croisement(int questions, int unanimes, int unanimesJustes, int voteJustes, int sansMajorite,
                             int oracle, int meilleurSeul, String meilleur) {

        /** Part des réponses unanimes qui sont justes ; NaN sans unanimité. */
        public double fiabiliteUnanimite() {
            return unanimes == 0 ? Double.NaN : (double) unanimesJustes / unanimes;
        }
    }
}
