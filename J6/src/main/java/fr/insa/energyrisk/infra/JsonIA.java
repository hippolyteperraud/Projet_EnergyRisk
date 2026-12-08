package fr.insa.energyrisk.infra;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JSON de l'analyste IA, commun au client OpenAI et au dépôt des échanges : schéma de la réponse imposée (D15),
 * lecture de cette réponse.
 */
final class JsonIA {

    static final ObjectMapper JSON = new ObjectMapper();

    private JsonIA() {
    }

    /** La démarche, puis le nombre, dans cet ordre : le modèle écrit son calcul avant de donner le résultat. */
    record Reponse(String demarche, double valeur) {
    }

    /** Schéma strict : une démarche et un seul nombre, rien d'autre. */
    static ObjectNode schemaReponse() {
        ObjectNode schema = JSON.createObjectNode().put("type", "object");
        ObjectNode proprietes = schema.putObject("properties");
        proprietes.putObject("demarche").put("type", "string");
        proprietes.putObject("valeur").put("type", "number");
        schema.putArray("required").add("demarche").add("valeur");
        schema.put("additionalProperties", false);
        return schema;
    }

    /** Lit la réponse imposée (contenu du message) ; IllegalArgumentException si elle est hors format. */
    static Reponse reponse(String contenu) {
        JsonNode racine;
        try {
            racine = JSON.readTree(contenu);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("réponse JSON illisible", e);
        }
        if (racine == null || !racine.path("demarche").isTextual() || !racine.path("valeur").isNumber()) {
            throw new IllegalArgumentException("réponse sans démarche ou sans valeur numérique");
        }
        return new Reponse(racine.get("demarche").asText(), racine.get("valeur").asDouble());
    }

    static String json(Object valeur) {
        try {
            return JSON.writeValueAsString(valeur);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static Map<String, Object> carte(String json) {
        try {
            return JSON.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() { });
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("JSON illisible", e);
        }
    }
}
