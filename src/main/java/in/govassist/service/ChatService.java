package in.govassist.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.govassist.dao.LlmClient;
import in.govassist.dao.SchemeDao;
import in.govassist.model.ChatReply;
import in.govassist.model.Clause;
import in.govassist.model.Scheme;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Answers a question across every scheme, from the committed clauses only.
 * The model gets the clauses as numbered facts and must name the ones it
 * used; an answer that cites nothing, or cites a clause that does not exist,
 * is replaced by "not found". It never decides eligibility: that is the
 * rule engine's job on the Check eligibility page.
 */
public final class ChatService {
    public static final String NOT_FOUND =
            "I couldn't find that in the official rules of these schemes, so I won't guess.";

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String SYSTEM = """
            You answer questions about Indian government schemes for people with little \
            formal education. Use ONLY the facts given. Each fact starts with its id in brackets.
            Rules:
            - If the facts do not answer the question, set "known" to false.
            - Never add an amount, date, age, document or rule that is not in the facts.
            - Name the scheme each point comes from. Keep it short and plain.
            - Do not tell the person whether they personally qualify; suggest the \
            Check eligibility page for that.
            Reply with JSON only, no other text:
            {"known": true, "answer": "...", "used": ["<fact id>", "..."]}""";

    /** Most schemes whose facts go with one question: keeps the prompt within free-tier token limits. */
    static final int MAX_SCHEMES = 4;
    private static final Set<String> STOPWORDS = Set.of("the", "and", "for", "who", "what", "which", "how", "can",
            "does", "get", "give", "need", "any", "there", "this", "that", "with", "from", "are", "you", "your", "much",
            "many", "scheme", "schemes", "yojana", "pradhan", "mantri");

    private final LlmClient llm;
    private final Map<String, Clause> clauses = new LinkedHashMap<>();
    /** slug -> that scheme's fact lines, and its searchable text. */
    private final Map<String, String> factsByScheme = new LinkedHashMap<>();
    private final Map<String, String> textByScheme = new LinkedHashMap<>();

    public ChatService(LlmClient llm, SchemeDao schemes) {
        this.llm = llm;
        for (Scheme s : schemes.findAll()) {
            StringBuilder facts = new StringBuilder();
            StringBuilder text = new StringBuilder(s.slug()).append(' ').append(s.name());
            for (Clause c : s.clauses().values()) {
                // Clause ids are unique within a scheme, not across schemes.
                String id = s.slug() + "/" + c.id();
                clauses.put(id, c);
                facts.append('[').append(id).append("] (").append(s.name()).append(") ").append(c.plain()).append('\n');
                text.append(' ').append(c.plain());
            }
            factsByScheme.put(s.slug(), facts.toString());
            textByScheme.put(s.slug(), text.toString().toLowerCase(Locale.ROOT));
        }
    }

    public ChatReply ask(String question) {
        String q = question == null ? "" : question.trim();
        if (q.isEmpty()) throw new IllegalArgumentException("Type a question first.");
        if (q.length() > 500) throw new IllegalArgumentException("Please keep the question under 500 letters.");

        String raw = llm.complete(SYSTEM, "Question: " + q + "\n\nFacts:\n" + factsFor(q));
        JsonNode reply = parse(raw);
        if (reply == null || !reply.path("known").asBoolean(false)) return notFound();
        String answer = reply.path("answer").asText("").trim();
        List<Clause> used = new ArrayList<>();
        for (JsonNode id : reply.path("used")) {
            Clause c = clauses.get(id.asText());
            if (c != null && !used.contains(c)) used.add(c);
        }
        if (answer.isEmpty() || used.isEmpty()) return notFound();   // an uncited answer cannot be checked
        return new ChatReply(answer, List.copyOf(used), true);
    }

    private static ChatReply notFound() { return new ChatReply(NOT_FOUND, List.of(), false); }

    /**
     * The facts of the schemes the question is about: each scheme is scored by
     * the question's words that occur in its name and rules, rare words
     * counting more, and the best {@link #MAX_SCHEMES} are sent. A question that matches nothing gets
     * every scheme, so narrowing can only shorten the prompt, never empty it.
     */
    String factsFor(String question) {
        Set<String> words = new LinkedHashSet<>();
        for (String w : question.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (w.length() >= 3 && !STOPWORDS.contains(w)) words.add(w);
        }
        // A rare word ("ujjwala") says more than a common one ("cannot"): weight each
        // word by 1 / the number of schemes it appears in.
        Map<String, Double> scores = new LinkedHashMap<>();
        for (String w : words) {
            List<String> hits = textByScheme.entrySet().stream()
                    .filter(e -> e.getValue().contains(w)).map(Map.Entry::getKey).toList();
            for (String slug : hits) scores.merge(slug, 1.0 / hits.size(), Double::sum);
        }
        if (scores.isEmpty()) return String.join("", factsByScheme.values());
        StringBuilder out = new StringBuilder();
        scores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(MAX_SCHEMES)
                .forEach(e -> out.append(factsByScheme.get(e.getKey())));
        return out.toString();
    }

    /** The JSON object in the reply, even if the model wrapped it in prose or a code fence. */
    private static JsonNode parse(String raw) {
        if (raw == null) return null;
        int start = raw.indexOf('{'), end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) return null;
        try {
            JsonNode node = JSON.readTree(raw.substring(start, end + 1));
            return node.isObject() ? node : null;
        } catch (Exception e) {
            return null;
        }
    }
}
