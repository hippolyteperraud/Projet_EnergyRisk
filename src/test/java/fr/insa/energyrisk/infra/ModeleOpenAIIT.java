package fr.insa.energyrisk.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import fr.insa.energyrisk.doubles.IA;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.QuestionFermee;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.ia.StatutVerification;
import fr.insa.energyrisk.modele.domaine.ia.Verificateur;
import fr.insa.energyrisk.modele.domaine.port.ModeleLangage;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Client OpenAI contre un faux serveur HTTP local qui rejoue des réponses au format de l'API
 * « Chat Completions » ; un dernier test appelle la vraie API (clé et -Denergyrisk.reseau=true).
 */
class ModeleOpenAIIT {

    static {
        // Comme App.main, et avant tout client HTTP : le contexte TLS par défaut ne lit ce réglage qu'une fois
        if (System.getProperty("os.name", "").startsWith("Windows")) {
            System.setProperty("javax.net.ssl.trustStoreType", "Windows-ROOT");
        }
    }

    static final ObjectMapper JSON = new ObjectMapper();
    static final GabaritPrompt PROMPT = new GabaritPrompt("test", "Tu es un analyste.");
    static final String QUESTION = "Quelle est mon exposition nette, positions physiques et contrats compris ?";

    HttpServer serveur;
    final List<JsonNode> requetes = new ArrayList<>();
    final List<String> autorisations = new ArrayList<>();
    final List<Integer> statuts = new ArrayList<>();
    final List<String> reponses = new ArrayList<>();
    ModeleOpenAI modele;

    @BeforeEach
    void demarrer() throws IOException {
        serveur = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serveur.createContext("/v1/chat/completions", echange -> {
            requetes.add(JSON.readTree(echange.getRequestBody()));
            autorisations.add(echange.getRequestHeaders().getFirst("Authorization"));
            byte[] corps = reponses.remove(0).getBytes(StandardCharsets.UTF_8);
            echange.sendResponseHeaders(statuts.isEmpty() ? 200 : statuts.remove(0), corps.length);
            try (OutputStream sortie = echange.getResponseBody()) {
                sortie.write(corps);
            }
        });
        serveur.start();
        modele = new ModeleOpenAI(() -> "cle-de-test",
                URI.create("http://127.0.0.1:" + serveur.getAddress().getPort() + "/v1/chat/completions"));
    }

    @AfterEach
    void arreter() {
        serveur.stop(0);
    }

    static String message(String contenuMessage, int jetons) {
        return "{\"id\": \"chatcmpl-1\", \"object\": \"chat.completion\", \"model\": \"gpt-4o-mini\", "
                + "\"choices\": [{\"index\": 0, \"message\": " + contenuMessage + ", \"finish_reason\": \"stop\"}], "
                + "\"usage\": {\"prompt_tokens\": 100, \"completion_tokens\": 20, \"total_tokens\": " + jetons + "}}";
    }

    static String finale(String demarche, double valeur) throws IOException {
        String structuree = "{\"demarche\": \"" + demarche + "\", \"valeur\": " + valeur + "}";
        return message("{\"role\": \"assistant\", \"content\": " + JSON.writeValueAsString(structuree) + ", \"refusal\": null}", 120);
    }

    ReponseIA envoyer() {
        return modele.envoyer(PROMPT, IA.fiche(), QUESTION, "gpt-4o-mini");
    }

    @Test
    void requeteSansOutilEtReponseStructuree() throws IOException {
        reponses.add(finale("4 000 000 + 2 500 000 - 3 200 000", 3_300_000));

        ReponseIA r = envoyer();

        JsonNode requete = requetes.get(0);
        assertEquals("Bearer cle-de-test", autorisations.get(0));
        assertEquals("gpt-4o-mini", requete.path("model").asText());
        assertEquals(0, requete.path("temperature").asInt());
        assertEquals("system", requete.path("messages").get(0).path("role").asText());
        JsonNode schema = requete.path("response_format").path("json_schema");
        assertTrue(schema.path("strict").asBoolean());
        assertEquals(2, schema.path("schema").path("properties").size());
        assertEquals("number", schema.path("schema").path("properties").path("valeur").path("type").asText());
        assertEquals(3_300_000, r.valeur());
        assertEquals("4 000 000 + 2 500 000 - 3 200 000", r.demarche());
        assertEquals(120, r.jetons());
        assertTrue(r.brute().contains("content"));
        assertEquals(100, r.jetonsEntree());                  // détail facturé : coût exact, modèle par modèle
        assertEquals(20, r.jetonsSortie());
        assertEquals(0.0, r.temperature());                   // celle de la requête, notée avec la réponse
    }

    // ------------------------------------------------------------------ tous les modèles de l'API

    static final String TEMPERATURE_REFUSEE = "{\"error\": {\"message\": \"Unsupported value: 'temperature' does not support 0 with "
            + "this model. Only the default (1) value is supported.\", \"type\": \"invalid_request_error\", "
            + "\"param\": \"temperature\", \"code\": \"unsupported_value\"}}";

    /** Un modèle qui raisonne refuse la température nulle : la question lui est renvoyée sans, et il est retenu. */
    @Test
    void modeleQuiRefuseLaTemperatureNulle() throws IOException {
        statuts.add(400);
        reponses.add(TEMPERATURE_REFUSEE);
        reponses.add(finale("calcul", 3_300_000));
        reponses.add(finale("calcul", 3_300_000));

        ReponseIA r = modele.envoyer(PROMPT, IA.fiche(), QUESTION, "gpt-5-nano");
        ReponseIA suivante = modele.envoyer(PROMPT, IA.fiche(), QUESTION, "gpt-5-nano");

        assertEquals(3_300_000, r.valeur());
        assertEquals(1.0, r.temperature());                   // le modèle a imposé la sienne
        assertEquals(1.0, suivante.temperature());
        assertEquals(3, requetes.size());                     // un seul refus, puis plus jamais de température
        assertEquals(0, requetes.get(0).path("temperature").asInt());
        assertTrue(requetes.get(1).path("temperature").isMissingNode());
        assertTrue(requetes.get(2).path("temperature").isMissingNode());
        assertEquals(requetes.get(0).path("messages"), requetes.get(1).path("messages"));
    }

    @Test
    void effortDeRaisonnementDansLeNomDuModele() throws IOException {
        reponses.add(finale("calcul", 1));
        modele.envoyer(PROMPT, IA.fiche(), QUESTION, "gpt-5-nano@low");
        assertEquals("gpt-5-nano", requetes.get(0).path("model").asText());
        assertEquals("low", requetes.get(0).path("reasoning_effort").asText());

        reponses.add(finale("calcul", 1));
        envoyer();
        assertTrue(requetes.get(1).path("reasoning_effort").isMissingNode());
    }

    /** Erreurs propres à un modèle : bloquantes, pour ne pas enchaîner des questions vouées à l'échec. */
    @Test
    void modeleInconnuOuReglageRefuse() {
        statuts.add(404);
        reponses.add("{\"error\": {\"message\": \"The model `gpt-9` does not exist or you do not have access to it.\", "
                + "\"type\": \"invalid_request_error\", \"param\": null, \"code\": \"model_not_found\"}}");
        ExceptionMetier inconnu = assertThrows(ExceptionMetier.class, () -> modele.envoyer(PROMPT, IA.fiche(), QUESTION, "gpt-9"));
        assertEquals("MODELE_IA_INCONNU", inconnu.getCode());
        assertTrue(inconnu.getMessage().contains("gpt-9"));

        statuts.add(400);
        reponses.add("{\"error\": {\"message\": \"Unsupported parameter: 'reasoning_effort' is not supported with this model.\", "
                + "\"type\": \"invalid_request_error\", \"param\": \"reasoning_effort\", \"code\": \"unsupported_parameter\"}}");
        ExceptionMetier refuse = assertThrows(ExceptionMetier.class, () -> modele.envoyer(PROMPT, IA.fiche(), QUESTION, "gpt-4o-mini@low"));
        assertEquals("PARAMETRE_IA_REFUSE", refuse.getCode());
        assertTrue(refuse.getMessage().contains("reasoning_effort"));

        assertTrue(ModeleLangage.ERREURS_BLOQUANTES.containsAll(ModeleLangage.ERREURS_DU_MODELE));
        assertEquals(2, requetes.size());
    }

    @Test
    void lIANaAucunOutilEtNeRecoitQueLesPositions() throws IOException {
        reponses.add(finale("calcul", 1));

        envoyer();

        JsonNode requete = requetes.get(0);
        assertTrue(requete.path("tools").isMissingNode());
        assertTrue(requete.path("parallel_tool_calls").isMissingNode());
        assertEquals(2, requete.path("messages").size());                    // système, puis positions et question
        String envoye = requete.path("messages").get(1).path("content").asText();
        assertTrue(envoye.contains("\"positions\"") && envoye.endsWith("Question : " + QUESTION));
        String positions = envoye.substring(0, envoye.indexOf("Question : "));
        for (String absent : List.of("exposition", "volatilites", "correlations", "risque_portefeuille", "crises", "parametres")) {
            assertFalse(positions.contains(absent), absent);
        }
        assertFalse(envoye.contains("3300000"));                             // la bonne réponse n'y est pas
    }

    @Test
    void erreursDuService() throws IOException {
        statuts.add(401);
        reponses.add("{\"error\": {\"message\": \"Incorrect API key\"}}");
        assertEquals("CLE_IA_REFUSEE", assertThrows(ExceptionMetier.class, this::envoyer).getCode());

        statuts.add(500);
        reponses.add("{\"error\": {\"message\": \"panne\"}}");
        ExceptionMetier panne = assertThrows(ExceptionMetier.class, this::envoyer);
        assertTrue(panne.getMessage().contains("panne"));

        statuts.add(429);
        reponses.add("{\"error\": {\"message\": \"You exceeded your current quota\", \"type\": \"insufficient_quota\", \"code\": \"insufficient_quota\"}}");
        ExceptionMetier sansCredit = assertThrows(ExceptionMetier.class, this::envoyer);
        assertEquals("CREDIT_IA", sansCredit.getCode());
        assertTrue(sansCredit.getMessage().contains("platform.openai.com"));

        statuts.add(429);
        reponses.add("{\"error\": {\"message\": \"Credit balance is exhausted\", \"type\": \"insufficient_quota\", \"code\": \"credit_balance_exhausted\"}}");
        assertEquals("CREDIT_IA", assertThrows(ExceptionMetier.class, this::envoyer).getCode());

        statuts.add(429);
        reponses.add("{\"error\": {\"message\": \"Rate limit reached\", \"type\": \"tokens\", \"code\": \"rate_limit_exceeded\"}}");
        assertEquals("DEBIT_IA", assertThrows(ExceptionMetier.class, this::envoyer).getCode());
    }

    @Test
    void reponsesHorsFormat() {
        for (String contenu : List.of("\"pas du JSON\"", "\"{\\\"demarche\\\": \\\"x\\\"}\"",
                "\"{\\\"demarche\\\": \\\"x\\\", \\\"valeur\\\": \\\"beaucoup\\\"}\"")) {
            reponses.add(message("{\"role\": \"assistant\", \"content\": " + contenu + "}", 10));
            assertEquals("REPONSE_HORS_FORMAT", assertThrows(ExceptionMetier.class, this::envoyer).getCode(), contenu);
        }
        reponses.add(message("{\"role\": \"assistant\", \"content\": null, \"tool_calls\": [{\"id\": \"c\"}]}", 10));
        assertEquals("REPONSE_HORS_FORMAT", assertThrows(ExceptionMetier.class, this::envoyer).getCode());

        reponses.add(message("{\"role\": \"assistant\", \"content\": null, \"refusal\": \"Je ne peux pas.\"}", 10));
        assertEquals("REFUS_IA", assertThrows(ExceptionMetier.class, this::envoyer).getCode());
    }

    @Test
    void cleAbsente() {
        ModeleOpenAI sansCle = new ModeleOpenAI(() -> null, URI.create("http://127.0.0.1:1/"));
        assertEquals("CLE_IA_ABSENTE", assertThrows(ExceptionMetier.class,
                () -> sansCle.envoyer(PROMPT, IA.fiche(), QUESTION, "m")).getCode());
    }

    /** Essai réel : la vraie API respecte le format imposé ; son nombre est comparé à la bonne réponse. */
    @Test
    void vraieApi() {
        assumeTrue(System.getenv("OPENAI_API_KEY") != null && Boolean.getBoolean("energyrisk.reseau"),
                "réservé à un essai réel : OPENAI_API_KEY et -Denergyrisk.reseau=true");
        ReponseIA r = ModeleOpenAI.parDefaut().envoyer(new DepotIASQLite(null).chargerPrompt(), IA.fiche(), QUESTION, "gpt-4o-mini");
        assertEquals(StatutVerification.JUSTE, new Verificateur().verifier(QuestionFermee.EXPOSITION_NETTE, IA.fiche(), r.valeur()).statut(),
                r.demarche());
    }
}
