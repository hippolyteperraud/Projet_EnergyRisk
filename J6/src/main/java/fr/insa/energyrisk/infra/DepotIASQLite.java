package fr.insa.energyrisk.infra;

import com.fasterxml.jackson.databind.JsonNode;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.LigneFiche;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.ia.ResultatVerification;
import fr.insa.energyrisk.modele.domaine.ia.ScoreBanc;
import fr.insa.energyrisk.modele.domaine.ia.StatutVerification;
import fr.insa.energyrisk.modele.domaine.port.DepotIA;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Prompt et banc d'essai (ressources versionnées de l'application), tables echange_ia et verification, export CSV
 * des scores. Un échange est enregistré avec sa fiche et le message brut du modèle, ce qui permet de le revérifier
 * sans nouvel appel à l'IA. Les échanges de l'ancien banc à outils restent en base, sans être relus (leur consommation
 * compte toujours).
 */
public class DepotIASQLite implements DepotIA {

    private static final String PROMPT = "/fr/insa/energyrisk/ia/prompt.txt";
    private static final String BANC = "/fr/insa/energyrisk/ia/banc_v2.json";
    /** Colonne obligatoire de la table : l'IA n'a plus qu'une manière de répondre, sans outil. */
    private static final String MODE = "IA seule";
    private static final String CHIFFRE = "valeur";
    private static final String COLONNES = "id, date, modele, version_prompt, version_banc, question_id, question, fiche, "
            + "reponse_brute, jetons, duree_ms, erreur";

    private final BaseSQLite base;

    public DepotIASQLite(BaseSQLite base) {
        this.base = base;
    }

    @Override
    public GabaritPrompt chargerPrompt() {
        String texte = ressource(PROMPT);
        int finPremiereLigne = texte.indexOf('\n');
        String entete = texte.substring(0, finPremiereLigne).strip();
        if (!entete.startsWith("version:")) {
            throw new ExceptionTechnique("prompt.txt doit commencer par « version: »", null);
        }
        return new GabaritPrompt(entete.substring("version:".length()).strip(), texte.substring(finPremiereLigne + 1).strip());
    }

    /** Le banc se suffit à lui-même : instruments, tailles et prix figés sont dans le fichier, pas dans la base. */
    @Override
    public BancEssai chargerBanc() {
        try {
            JsonNode racine = JsonIA.JSON.readTree(ressource(BANC));
            JsonNode instruments = racine.path("instruments");
            Map<String, FichePositions> portefeuilles = new LinkedHashMap<>();
            racine.path("portefeuilles").fields().forEachRemaining(p -> {
                List<LigneFiche> lignes = new ArrayList<>();
                for (JsonNode ligne : p.getValue()) {
                    String code = ligne.path("instrument").asText();
                    JsonNode i = instruments.path(code);
                    lignes.add(new LigneFiche(code, i.path("libelle").asText(), "contrat".equals(i.path("type").asText()),
                            ligne.path("quantite").asDouble(), i.path("unite").asText(), i.path("taille").asDouble(),
                            i.path("prix").asDouble()));
                }
                portefeuilles.put(p.getKey(), new FichePositions(lignes));
            });
            return BancEssai.complet(racine.path("version").asText(), portefeuilles);
        } catch (IOException e) {
            throw new ExceptionTechnique("Banc d'essai illisible", e);
        }
    }

    @Override
    public long enregistrer(EchangeIA e) {
        String sql = "INSERT INTO echange_ia (date, mode, modele, version_prompt, version_banc, question_id, question, fiche, "
                + "reponse_brute, jetons, duree_ms, erreur) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connexion = base.connexion()) {
            connexion.setAutoCommit(false);
            try {
                long id;
                try (PreparedStatement r = connexion.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    ReponseIA reponse = e.reponse();
                    r.setString(1, e.date().toString());
                    r.setString(2, MODE);
                    r.setString(3, e.modele());
                    r.setString(4, e.versionPrompt());
                    r.setString(5, e.versionBanc());
                    r.setString(6, e.questionId());
                    r.setString(7, e.question());
                    r.setString(8, JsonIA.json(e.fiche().contenu()));
                    r.setString(9, reponse == null ? null : JsonIA.json(reponseEnregistree(reponse)));
                    if (reponse == null) {
                        r.setNull(10, Types.INTEGER);
                        r.setNull(11, Types.INTEGER);
                    } else {
                        r.setInt(10, reponse.jetons());
                        r.setLong(11, reponse.dureeMs());
                    }
                    r.setString(12, e.erreur());
                    r.executeUpdate();
                    try (ResultSet cle = r.getGeneratedKeys()) {
                        cle.next();
                        id = cle.getLong(1);
                    }
                }
                if (e.verification() != null) {
                    enregistrerVerification(connexion, id, e);
                }
                connexion.commit();
                return id;
            } catch (SQLException | RuntimeException erreur) {
                connexion.rollback();
                throw erreur;
            }
        } catch (SQLException erreur) {
            throw new ExceptionTechnique("Enregistrement de l'échange avec l'IA impossible", erreur);
        }
    }

    @Override
    public List<EchangeIA> echanges(String versionBanc, String modele) {
        return lire("SELECT " + COLONNES + " FROM echange_ia WHERE version_banc = ? AND modele = ? ORDER BY id", versionBanc, modele);
    }

    @Override
    public List<EchangeIA> echangesAnalyste(String modele) {
        return lire("SELECT " + COLONNES + " FROM echange_ia WHERE version_banc IS NULL AND question_id IS NOT NULL "
                + "AND modele = ? ORDER BY id", modele);
    }

    @Override
    public List<Path> exporter(ResultatBanc resultat, Path dossier) {
        try {
            Files.createDirectories(dossier);
            Path scores = dossier.resolve("banc_scores.csv");
            List<String> lignes = new ArrayList<>(List.of("groupe;libelle;questions;justes;approchees;fausses;sans_reponse;taux"));
            lignes.add(ligne(resultat.total()));
            resultat.scores().forEach(s -> lignes.add(ligne(s)));
            lignes.add("jetons=" + resultat.jetons() + ";cout_dollars=" + format(resultat.cout())
                    + ";duree_s=" + format(resultat.dureeMs() / 1000.0) + ";;;;;");
            Files.write(scores, lignes, StandardCharsets.UTF_8);
            Path details = dossier.resolve("banc_details.csv");
            List<String> detail = new ArrayList<>(List.of("portefeuille;question;valeur_ia;bonne_reponse;ecart;statut;erreur"));
            for (ResultatBanc.Detail d : resultat.details()) {
                detail.add(String.join(";", d.question().portefeuille(), d.question().question().name(),
                        d.repondue() ? format(d.echange().reponse().valeur()) : "", format(d.reference()),
                        d.repondue() ? format(d.echange().verification().ecart()) : "",
                        d.repondue() ? d.statut().name() : "SANS_REPONSE",
                        d.echange() == null || d.echange().erreur() == null ? "" : d.echange().erreur().replace(';', ',')));
            }
            Files.write(details, detail, StandardCharsets.UTF_8);
            return List.of(scores, details);
        } catch (IOException e) {
            throw new ExceptionTechnique("Export du banc d'essai impossible : " + dossier, e);
        }
    }

    private static String ligne(ScoreBanc s) {
        return String.join(";", s.groupe(), s.libelle(), String.valueOf(s.questions()), String.valueOf(s.justes()),
                String.valueOf(s.approchees()), String.valueOf(s.fausses()), String.valueOf(s.sansReponse()), format(s.taux()));
    }

    // ------------------------------------------------------------------ lecture et écriture

    private List<EchangeIA> lire(String sql, String... parametres) {
        List<EchangeIA> echanges = new ArrayList<>();
        try (Connection connexion = base.connexion(); PreparedStatement r = connexion.prepareStatement(sql)) {
            for (int i = 0; i < parametres.length; i++) {
                r.setString(i + 1, parametres[i]);
            }
            try (ResultSet l = r.executeQuery()) {
                while (l.next()) {
                    echanges.add(lire(connexion, l));
                }
            }
        } catch (SQLException e) {
            throw new ExceptionTechnique("Lecture des échanges avec l'IA impossible", e);
        }
        return echanges;
    }

    private EchangeIA lire(Connection connexion, ResultSet l) throws SQLException {
        long id = l.getLong("id");
        String erreur = l.getString("erreur");
        ReponseIA reponse = null;
        if (erreur == null && l.getString("reponse_brute") != null) {
            Map<String, Object> enregistree = JsonIA.carte(l.getString("reponse_brute"));
            reponse = new ReponseIA((String) enregistree.get("demarche"), ((Number) enregistree.get("valeur")).doubleValue(),
                    l.getInt("jetons"), l.getLong("duree_ms"), (String) enregistree.get("brute"));
        }
        return new EchangeIA(id, LocalDateTime.parse(l.getString("date")), l.getString("modele"), l.getString("version_prompt"),
                l.getString("version_banc"), l.getString("question_id"), l.getString("question"),
                FichePositions.depuisContenu(JsonIA.carte(l.getString("fiche"))), reponse,
                reponse == null ? null : verification(connexion, id), erreur);
    }

    /** La réponse lue et le message brut du modèle. */
    private static Map<String, Object> reponseEnregistree(ReponseIA reponse) {
        Map<String, Object> enregistree = new LinkedHashMap<>();
        enregistree.put("demarche", reponse.demarche());
        enregistree.put("valeur", reponse.valeur());
        enregistree.put("brute", reponse.brute());
        return enregistree;
    }

    private static void enregistrerVerification(Connection connexion, long id, EchangeIA e) throws SQLException {
        try (PreparedStatement r = connexion.prepareStatement("INSERT INTO verification (echange_id, chiffre, type, valeur_ia, "
                + "valeur_ref, ecart, statut) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            ResultatVerification v = e.verification();
            r.setLong(1, id);
            r.setString(2, CHIFFRE);
            r.setString(3, e.questionFermee().name());
            r.setDouble(4, v.valeurIA());
            r.setDouble(5, v.reference());
            r.setDouble(6, v.ecartRelatif());
            r.setString(7, v.statut().name());
            r.executeUpdate();
        }
    }

    private static ResultatVerification verification(Connection connexion, long id) throws SQLException {
        try (PreparedStatement r = connexion.prepareStatement(
                "SELECT valeur_ia, valeur_ref, statut FROM verification WHERE echange_id = ? AND chiffre = ?")) {
            r.setLong(1, id);
            r.setString(2, CHIFFRE);
            try (ResultSet l = r.executeQuery()) {
                return l.next() ? new ResultatVerification(l.getDouble(1), l.getDouble(2), StatutVerification.valueOf(l.getString(3))) : null;
            }
        }
    }

    private static String ressource(String chemin) {
        try (InputStream flux = DepotIASQLite.class.getResourceAsStream(chemin)) {
            if (flux == null) {
                throw new ExceptionTechnique("Ressource absente : " + chemin, null);
            }
            return new String(flux.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ExceptionTechnique("Ressource illisible : " + chemin, e);
        }
    }

    private static String format(double valeur) {
        return String.format(Locale.ROOT, "%.4f", valeur);
    }
}
