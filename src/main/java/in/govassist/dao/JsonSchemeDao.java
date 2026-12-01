package in.govassist.dao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.govassist.model.AttributeSpec;
import in.govassist.model.Clause;
import in.govassist.model.Condition;
import in.govassist.model.Scheme;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads the committed build output (rules.json, clauses.jsonl,
 * attributes.json) from the classpath. These files are produced and
 * reviewed in the GovAssist corpus repo; see tools/sync_data.py.
 */
public final class JsonSchemeDao implements SchemeDao {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final List<Scheme> schemes;
    private final List<AttributeSpec> attributes;

    public JsonSchemeDao() {
        try {
            List<Scheme> loaded = new ArrayList<>();
            for (JsonNode slug : JSON.readTree(open("schemes/index.json"))) loaded.add(loadScheme(slug.asText()));
            this.schemes = List.copyOf(loaded);
            this.attributes = loadAttributes(schemes);
        } catch (IOException e) {
            throw new DataAccessException("Could not read the bundled scheme data", e);
        }
    }

    @Override public List<Scheme> findAll() { return schemes; }

    @Override public List<AttributeSpec> attributes() { return attributes; }

    private static InputStream open(String path) {
        InputStream in = JsonSchemeDao.class.getClassLoader().getResourceAsStream(path);
        if (in == null) throw new DataAccessException("Missing bundled resource " + path, null);
        return in;
    }

    private static Scheme loadScheme(String slug) throws IOException {
        JsonNode rules = JSON.readTree(open("schemes/" + slug + "/rules.json"));
        List<Condition> conditions = new ArrayList<>();
        for (JsonNode c : rules.get("conditions")) {
            List<String> reads = new ArrayList<>();
            c.path("reads").forEach(r -> reads.add(r.asText()));
            conditions.add(new Condition(c.get("id").asText(), c.get("expr").asText(),
                    c.path("clause").asText(null), c.path("asks").asText(null), List.copyOf(reads)));
        }
        String decision = rules.path("decision").asText("ALL(conditions)").trim().toUpperCase();
        if (!decision.matches("(ALL|ANY)\\s*\\(\\s*CONDITIONS\\s*\\)")) {
            throw new DataAccessException("Unsupported decision '" + decision + "' in " + slug, null);
        }

        Map<String, Clause> clauses = new LinkedHashMap<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(open("schemes/" + slug + "/clauses.jsonl"), StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.isBlank()) continue;
                JsonNode c = JSON.readTree(line);
                Integer page = c.hasNonNull("page") ? c.get("page").asInt() : null;
                clauses.put(c.get("id").asText(), new Clause(c.get("id").asText(), c.path("type").asText(),
                        c.path("plain").asText(), c.path("quote").asText(), page, c.path("source_url").asText(null)));
            }
        }
        return new Scheme(slug, rules.path("name_en").asText(slug), rules.path("authority").asText(null),
                decision.startsWith("ALL") ? "ALL" : "ANY", List.copyOf(conditions), Collections.unmodifiableMap(clauses));
    }

    private static List<AttributeSpec> loadAttributes(List<Scheme> schemes) throws IOException {
        JsonNode all = JSON.readTree(open("attributes.json"));
        Set<String> used = new LinkedHashSet<>();
        for (Scheme s : schemes) for (Condition c : s.conditions()) used.addAll(c.reads());
        List<AttributeSpec> specs = new ArrayList<>();
        for (String name : used) {
            JsonNode a = all.get(name);
            if (a == null) throw new DataAccessException("No question text for attribute " + name, null);
            JsonNode value = a.path("value");
            AttributeSpec.Kind kind = a.has("value") ? AttributeSpec.Kind.NUMBER
                    : a.has("affirmative_is") ? AttributeSpec.Kind.CHOICE : AttributeSpec.Kind.BOOLEAN;
            specs.add(new AttributeSpec(name, a.path("label").asText(name), a.path("ask").asText(name),
                    a.path("help").asText(null), a.path("unit").asText(null), kind,
                    value.hasNonNull("min") ? value.get("min").asDouble() : null,
                    value.hasNonNull("max") ? value.get("max").asDouble() : null,
                    value.path("integer").asBoolean(false), a.path("affirmative_is").asText(null),
                    a.path("i18n").path("hi").path("ask").asText(null)));
        }
        return List.copyOf(specs);
    }
}
