package fr.insa.energyrisk.infra;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.port.ModeleLangage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Modèle de langage par l'API « Chat Completions » d'OpenAI, avec une sortie structurée stricte (D15) et aucun
 * outil. Ne reçoit que la question et la fiche des positions (ENF-09). Clé lue dans OPENAI_API_KEY.
 */
public class ModeleOpenAI implements ModeleLangage {

    public static final URI ADRESSE = URI.create("https://api.openai.com/v1/chat/completions");
    public static final Duration DELAI = Duration.ofSeconds(60);
    private static final Set<String> CODES_SANS_CREDIT = Set.of("insufficient_quota", "credit_balance_exhausted");

    private final Supplier<String> cle;
    private final URI adresse;
    private final HttpClient client;

    public ModeleOpenAI(Supplier<String> cle, URI adresse) {
        this.cle = cle;
        this.adresse = adresse;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    /** Clé dans la variable d'environnement OPENAI_API_KEY, adresse officielle de l'API. */
    public static ModeleOpenAI parDefaut() {
        return new ModeleOpenAI(() -> System.getenv("OPENAI_API_KEY"), ADRESSE);
    }

    @Override
    public ReponseIA envoyer(GabaritPrompt prompt, FichePositions fiche, String question, String nomModele) {
        String laCle = cle.get();
        if (laCle == null || laCle.isBlank()) {
            throw new ExceptionMetier("CLE_IA_ABSENTE", "Variable d'environnement OPENAI_API_KEY absente.");
        }
        HttpRequest requete = HttpRequest.newBuilder(adresse)
                .timeout(DELAI)
                .header("Authorization", "Bearer " + laCle)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JsonIA.json(corps(prompt, fiche, question, nomModele)), StandardCharsets.UTF_8))
                .build();
        long debut = System.nanoTime();
        HttpResponse<String> reponse;
        try {
            reponse = client.send(requete, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new ExceptionMetier("DELAI_IA", "Le service d'IA n'a pas répondu en " + DELAI.toSeconds() + " s.");
        } catch (IOException e) {
            throw new ExceptionMetier("IA_INJOIGNABLE", "Service d'IA injoignable : " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExceptionTechnique("Appel à l'IA interrompu", e);
        }
        verifierStatut(reponse);
        return lire(reponse.body(), (System.nanoTime() - debut) / 1_000_000);
    }

    /** Corps de la requête : prompt, positions et question, format de réponse imposé ; température nulle pour un calcul. */
    ObjectNode corps(GabaritPrompt prompt, FichePositions fiche, String question, String nomModele) {
        ObjectNode corps = JsonIA.JSON.createObjectNode().put("model", nomModele).put("temperature", 0);
        ArrayNode messages = corps.putArray("messages");
        messages.addObject().put("role", "system").put("content", prompt.texteSysteme());
        messages.addObject().put("role", "user").put("content",
                "Positions (JSON) :\n" + JsonIA.json(fiche.contenu()) + "\n\nQuestion : " + question);
        ObjectNode format = corps.putObject("response_format").put("type", "json_schema");
        format.putObject("json_schema").put("name", "reponse_analyste").put("strict", true)
                .set("schema", JsonIA.schemaReponse());
        return corps;
    }

    private static void verifierStatut(HttpResponse<String> reponse) {
        int statut = reponse.statusCode();
        if (statut == 200) {
            return;
        }
        if (statut == 401 || statut == 403) {
            throw new ExceptionMetier("CLE_IA_REFUSEE", "Clé OPENAI_API_KEY refusée (HTTP " + statut + ").");
        }
        if (statut == 429) {
            if (creditEpuise(reponse.body())) {
                throw new ExceptionMetier("CREDIT_IA", "Votre compte OpenAI n'a plus de crédit (HTTP 429) : la question "
                        + "n'a pas été traitée et rien n'a été facturé. Ajoutez du crédit sur platform.openai.com, "
                        + "rubrique Billing, puis reposez la question.");
            }
            throw new ExceptionMetier("DEBIT_IA", "Trop de questions envoyées à l'API d'IA en peu de temps (HTTP 429) : "
                    + "réessayez dans une minute.");
        }
        String message;
        try {
            message = JsonIA.JSON.readTree(reponse.body()).path("error").path("message").asText(reponse.body());
        } catch (IOException illisible) {
            message = reponse.body();
        }
        throw new ExceptionMetier("IA_ERREUR", "Erreur du service d'IA (HTTP " + statut + ") : " + message);
    }

    /** Un HTTP 429 signale soit un crédit épuisé (attendre n'y change rien), soit un débit trop élevé. */
    private static boolean creditEpuise(String corps) {
        try {
            JsonNode erreur = JsonIA.JSON.readTree(corps).path("error");
            return CODES_SANS_CREDIT.contains(erreur.path("code").asText())
                    || CODES_SANS_CREDIT.contains(erreur.path("type").asText());
        } catch (IOException illisible) {
            return false;
        }
    }

    /** Lit la réponse imposée : une démarche et un seul nombre. */
    static ReponseIA lire(String corps, long dureeMs) {
        JsonNode racine;
        try {
            racine = JsonIA.JSON.readTree(corps);
        } catch (IOException e) {
            throw new ExceptionMetier("REPONSE_HORS_FORMAT", "Réponse de l'IA illisible.");
        }
        JsonNode message = racine.path("choices").path(0).path("message");
        if (message.hasNonNull("refusal")) {
            throw new ExceptionMetier("REFUS_IA", "L'IA a refusé de répondre : " + message.get("refusal").asText());
        }
        if (!message.path("content").isTextual()) {
            throw new ExceptionMetier("REPONSE_HORS_FORMAT", "Réponse de l'IA sans contenu.");
        }
        try {
            JsonIA.Reponse reponse = JsonIA.reponse(message.get("content").asText());
            return new ReponseIA(reponse.demarche(), reponse.valeur(), racine.path("usage").path("total_tokens").asInt(),
                    dureeMs, message.toString());
        } catch (IllegalArgumentException e) {
            throw new ExceptionMetier("REPONSE_HORS_FORMAT", "Réponse de l'IA hors format : " + e.getMessage());
        }
    }
}
