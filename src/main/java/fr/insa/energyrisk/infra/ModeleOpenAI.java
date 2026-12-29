package fr.insa.energyrisk.infra;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.ia.CatalogueModelesIA;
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
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Modèle de langage par l'API « Chat Completions » d'OpenAI, avec une sortie structurée stricte et aucun
 * outil. Ne reçoit que la question et la fiche des positions. Clé lue dans OPENAI_API_KEY.
 * Tout modèle de l'API convient : un modèle qui raisonne refuse la température nulle, la question lui est alors
 * renvoyée sans température (une seule fois par modèle, retenu ensuite) ; « gpt-5-nano@low » demande un effort de
 * raisonnement ; un modèle inconnu ou retiré, ou un réglage refusé, arrête la série dès la première question.
 */
public class ModeleOpenAI implements ModeleLangage {

    public static final URI ADRESSE = URI.create("https://api.openai.com/v1/chat/completions");
    /** Un modèle qui raisonne peut réfléchir longtemps ; une réponse abandonnée trop tôt est facturée quand même. */
    public static final Duration DELAI = Duration.ofSeconds(120);
    private static final Set<String> CODES_SANS_CREDIT = Set.of("insufficient_quota", "credit_balance_exhausted");
    private static final Set<String> CODES_PARAMETRE_REFUSE = Set.of("unsupported_parameter", "unsupported_value");

    private final Supplier<String> cle;
    private final URI adresse;
    private final HttpClient client;
    /** Noms d'API des modèles qui ont refusé la température nulle : on ne la leur envoie plus. */
    private final Set<String> sansTemperature = ConcurrentHashMap.newKeySet();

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
        String nomApi = CatalogueModelesIA.nomApi(nomModele);
        boolean avecTemperature = !sansTemperature.contains(nomApi);
        long debut = System.nanoTime();
        HttpResponse<String> reponse = appeler(laCle, corps(prompt, fiche, question, nomModele, avecTemperature));
        if (avecTemperature && temperatureRefusee(reponse)) {
            // Requête refusée avant tout calcul du modèle : la même, sans température
            sansTemperature.add(nomApi);
            avecTemperature = false;
            reponse = appeler(laCle, corps(prompt, fiche, question, nomModele, false));
        }
        verifierStatut(reponse, nomModele);
        // Sans température dans la requête, le modèle applique celle de l'API par défaut : 1
        return lire(reponse.body(), (System.nanoTime() - debut) / 1_000_000).avecTemperature(avecTemperature ? 0 : 1);
    }

    private HttpResponse<String> appeler(String laCle, ObjectNode corps) {
        HttpRequest requete = HttpRequest.newBuilder(adresse)
                .timeout(DELAI)
                .header("Authorization", "Bearer " + laCle)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JsonIA.json(corps), StandardCharsets.UTF_8))
                .build();
        try {
            return client.send(requete, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new ExceptionMetier("DELAI_IA", "Le service d'IA n'a pas répondu en " + DELAI.toSeconds() + " s.");
        } catch (IOException e) {
            throw new ExceptionMetier("IA_INJOIGNABLE", "Service d'IA injoignable : " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExceptionTechnique("Appel à l'IA interrompu", e);
        }
    }

    /** Corps de la requête : prompt, positions et question, format de réponse imposé ; température nulle pour un calcul. */
    ObjectNode corps(GabaritPrompt prompt, FichePositions fiche, String question, String nomModele) {
        return corps(prompt, fiche, question, nomModele, true);
    }

    /** Sans température pour un modèle qui la refuse ; avec l'effort de raisonnement que porte le nom, s'il y en a un. */
    ObjectNode corps(GabaritPrompt prompt, FichePositions fiche, String question, String nomModele, boolean avecTemperature) {
        ObjectNode corps = JsonIA.JSON.createObjectNode().put("model", CatalogueModelesIA.nomApi(nomModele));
        if (avecTemperature) {
            corps.put("temperature", 0);
        }
        CatalogueModelesIA.effort(nomModele).ifPresent(effort -> corps.put("reasoning_effort", effort));
        ArrayNode messages = corps.putArray("messages");
        messages.addObject().put("role", "system").put("content", prompt.texteSysteme());
        messages.addObject().put("role", "user").put("content",
                "Positions (JSON) :\n" + JsonIA.json(fiche.contenu()) + "\n\nQuestion : " + question);
        ObjectNode format = corps.putObject("response_format").put("type", "json_schema");
        format.putObject("json_schema").put("name", "reponse_analyste").put("strict", true)
                .set("schema", JsonIA.schemaReponse());
        return corps;
    }

    /** Un modèle qui raisonne refuse toute autre température que celle par défaut (HTTP 400, paramètre « temperature »). */
    private static boolean temperatureRefusee(HttpResponse<String> reponse) {
        if (reponse.statusCode() != 400) {
            return false;
        }
        JsonNode erreur = erreur(reponse.body());
        return "temperature".equals(erreur.path("param").asText())
                || erreur.path("message").asText().toLowerCase(Locale.ROOT).contains("temperature");
    }

    private static JsonNode erreur(String corps) {
        try {
            return JsonIA.JSON.readTree(corps).path("error");
        } catch (IOException illisible) {
            return JsonIA.JSON.missingNode();
        }
    }

    /** Modèle inconnu ou retiré, réglage refusé : la même requête échouerait à chaque question, avec ce modèle. */
    private static void verifierStatut(HttpResponse<String> reponse, String nomModele) {
        int statut = reponse.statusCode();
        if (statut == 200) {
            return;
        }
        JsonNode erreur = erreur(reponse.body());
        String code = erreur.path("code").asText();
        String parametre = erreur.path("param").asText();
        if (statut == 404 || "model_not_found".equals(code)) {
            throw new ExceptionMetier("MODELE_IA_INCONNU", "Le modèle « " + nomModele + " » est inconnu de l'API, retiré, "
                    + "ou pas ouvert à votre compte (HTTP " + statut + ") : choisissez-en un autre.");
        }
        if (statut == 400 && (CODES_PARAMETRE_REFUSE.contains(code) || !parametre.isEmpty())) {
            throw new ExceptionMetier("PARAMETRE_IA_REFUSE", "Le modèle « " + nomModele + " » refuse un réglage de la requête"
                    + (parametre.isEmpty() ? "" : " (« " + parametre + " »)") + " : " + erreur.path("message").asText(reponse.body()));
        }
        verifierStatut(reponse);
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
            JsonNode usage = racine.path("usage");
            if (usage.path("prompt_tokens").isNumber() && usage.path("completion_tokens").isNumber()) {
                // Détail facturé : entrée et sortie, jetons de raisonnement compris dans la sortie
                return new ReponseIA(reponse.demarche(), reponse.valeur(), usage.path("total_tokens").asInt(), dureeMs,
                        message.toString(), usage.path("prompt_tokens").asInt(), usage.path("completion_tokens").asInt());
            }
            return new ReponseIA(reponse.demarche(), reponse.valeur(), racine.path("usage").path("total_tokens").asInt(),
                    dureeMs, message.toString());
        } catch (IllegalArgumentException e) {
            throw new ExceptionMetier("REPONSE_HORS_FORMAT", "Réponse de l'IA hors format : " + e.getMessage());
        }
    }
}
