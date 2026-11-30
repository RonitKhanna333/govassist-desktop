package in.govassist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.govassist.dao.JsonSchemeDao;
import in.govassist.engine.RuleEngine;
import in.govassist.model.Clause;
import in.govassist.model.EvalResult;
import in.govassist.model.Scheme;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The Java engine must agree with the Python engine on 720 generated
 * profiles over the 9 schemes: verdict, missing questions, cited clauses and
 * failed clauses (tools/sync_data.py writes parity.json from Python).
 */
class ParityTest {
    @Test void javaEngineMatchesPythonOnEveryCase() throws Exception {
        Map<String, Scheme> schemes = new LinkedHashMap<>();
        for (Scheme s : new JsonSchemeDao().findAll()) schemes.put(s.slug(), s);
        assertEquals(9, schemes.size());

        try (InputStream in = getClass().getClassLoader().getResourceAsStream("parity.json")) {
            JsonNode cases = new ObjectMapper().readTree(in);
            assertFalse(cases.isEmpty());
            int n = 0;
            for (JsonNode c : cases) {
                Map<String, Object> profile = new LinkedHashMap<>();
                c.get("profile").fields().forEachRemaining(e -> profile.put(e.getKey(), plain(e.getValue())));
                EvalResult r = RuleEngine.decide(schemes.get(c.get("scheme").asText()), profile);
                String where = "case " + n++ + " " + c.get("scheme").asText() + " " + profile;
                assertEquals(c.get("verdict").asText(), r.verdict().name(), where);
                assertEquals(strings(c.get("missing")), r.missingAttributes(), where);
                assertEquals(strings(c.get("cited")), ids(r.citations()), where);
                assertEquals(strings(c.get("failed")), ids(r.failedCitations()), where);
            }
        }
    }

    private static Object plain(JsonNode v) {
        return v.isBoolean() ? (Object) v.asBoolean() : v.isNumber() ? (Object) v.asDouble() : v.asText();
    }

    private static List<String> strings(JsonNode array) {
        List<String> out = new ArrayList<>();
        array.forEach(x -> out.add(x.asText()));
        return out;
    }

    private static List<String> ids(List<Clause> clauses) {
        return clauses.stream().map(Clause::id).toList();
    }
}
