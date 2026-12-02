package in.govassist.service;

import in.govassist.dao.CallDao;
import in.govassist.dao.SchemeDao;
import in.govassist.dao.VoiceClient;
import in.govassist.engine.SpokenAnswer;
import in.govassist.model.AttributeSpec;
import in.govassist.model.CallRecord;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Phone interviews. A call asks the questions this person has not answered
 * yet (at most {@link #MAX_QUESTIONS}, so it stays short). After it ends,
 * {@link #sync} fetches the transcript, finds the caller's reply to each
 * question by matching the agent's line to the question's own wording, reads
 * the reply with {@link SpokenAnswer} (no model), and saves what is clear.
 */
public final class CallService {
    public static final int MAX_QUESTIONS = 8;

    private final VoiceClient voice;
    private final CallDao calls;
    private final ProfileService profiles;
    private final List<AttributeSpec> questions;
    private final int maxMinutes;

    public CallService(VoiceClient voice, CallDao calls, ProfileService profiles, SchemeDao schemes, int maxMinutes) {
        this.voice = voice;
        this.calls = calls;
        this.profiles = profiles;
        this.questions = schemes.attributes();
        this.maxMinutes = maxMinutes;
    }

    /** +91 and 10 digits for an Indian mobile number given with or without the country code. */
    public static String normalizePhone(String raw) {
        String digits = raw == null ? "" : raw.replaceAll("[\\s()-]", "");
        if (digits.matches("[6-9]\\d{9}")) return "+91" + digits;
        if (digits.matches("(\\+91|91|0)[6-9]\\d{9}")) return "+91" + digits.substring(digits.length() - 10);
        throw new IllegalArgumentException("Enter a 10-digit Indian mobile number.");
    }

    public boolean needsSignIn() { return voice.needsSignIn(); }

    /** Signs in to the calling provider (the GovAssist website account). */
    public void signIn(String rawPhone, String password) {
        if (password == null || password.isEmpty()) throw new IllegalArgumentException("Enter your GovAssist website password.");
        voice.signIn(normalizePhone(rawPhone), password);
    }

    /** The questions a call for this person would ask now. */
    public List<AttributeSpec> pendingQuestions(long profileId) {
        Map<String, Object> answered = profiles.answers(profileId);
        return questions.stream().filter(q -> !answered.containsKey(q.name())).limit(MAX_QUESTIONS).toList();
    }

    public CallRecord placeCall(long profileId, String name, String rawPhone, String language) {
        String phone = normalizePhone(rawPhone);
        if (!language.equals("en") && !language.equals("hi")) throw new IllegalArgumentException("Unsupported language.");
        List<AttributeSpec> ask = pendingQuestions(profileId);   // also checks the profile is this account's
        if (ask.isEmpty()) throw new IllegalArgumentException("Every question is already answered for " + name + ".");
        if (history(profileId).stream().anyMatch(c -> c.status().equals("requested"))) {
            throw new IllegalArgumentException("A call is already in progress. Press Refresh once it has ended.");
        }
        long id = calls.create(profileId, phone, language);
        try {
            calls.setCallId(id, voice.startCall(phone, script(name, ask, language), language, maxMinutes));
        } catch (RuntimeException e) {
            calls.complete(id, "failed", List.of(), Map.of(), Map.of());
            throw e;
        }
        return history(profileId).get(0);
    }

    public List<CallRecord> history(long profileId) {
        profiles.answers(profileId);   // ownership check: throws for another account's profile
        return calls.findByProfile(profileId);
    }

    /** Processes this person's calls that have ended. Returns how many answers were saved. */
    public int sync(long profileId) {
        int saved = 0;
        for (CallRecord c : history(profileId)) {
            if (!c.status().equals("requested") || c.callId() == null) continue;
            VoiceClient.CallState state = voice.getCall(c.callId());
            if (!state.finished()) continue;
            List<String[]> transcript = state.transcript().stream().map(l -> new String[] {l.who(), l.text()}).toList();
            if (!state.answered()) {
                calls.complete(c.id(), "not_answered", transcript, Map.of(), Map.of());
                continue;
            }
            boolean parsed = state.answers() != null;   // the website already read the call
            Map<String, String> heard = parsed ? state.heard() : matchByQuestion(state.transcript(), c.language());
            Map<String, Object> values = new LinkedHashMap<>();
            for (String attribute : parsed ? state.answers().keySet() : heard.keySet()) {
                if (questions.stream().noneMatch(q -> q.name().equals(attribute))) continue;   // not a question in this app
                Object v = parsed ? state.answers().get(attribute) : read(spec(attribute), heard.get(attribute));
                if (v == null) continue;
                try {
                    values.putAll(profiles.validate(Map.of(attribute, v)));   // drop what fails validation, keep the rest
                } catch (IllegalArgumentException ignored) {
                    // out of range (e.g. a misheard age of 250): left unsaved, shown as heard
                }
            }
            if (!values.isEmpty()) {
                Map<String, Object> merged = new LinkedHashMap<>(profiles.answers(profileId));
                merged.putAll(values);
                profiles.saveAnswers(profileId, merged);
            }
            calls.complete(c.id(), "completed", transcript, heard, values);
            saved += values.size();
        }
        return saved;
    }

    // -- the call script ------------------------------------------------------

    String script(String name, List<AttributeSpec> ask, String language) {
        boolean hindi = language.equals("hi");
        StringBuilder sb = new StringBuilder();
        sb.append("You are a warm, patient helpline assistant from GovAssist, calling ").append(name)
          .append(", who asked for this call to check which government schemes they qualify for. ");
        sb.append(hindi ? "Speak ONLY simple, natural spoken Hindi (not Hinglish), with short sentences. "
                        : "Speak simple, clear Indian English with short sentences. ");
        sb.append("""
                Opening: greet them, say you are calling from GovAssist because they asked for a call, that it \
                takes about two minutes, and ask if now is a good time. If not, thank them and end the call.
                Rules:
                - Ask the questions below one at a time, in order, using exactly their words. Wait for each answer.
                - Never guess. If you could not hear, ask again; after the third try, move on.
                - Confirm every number back. "Don't know" is fine: say so and move on.
                - Never ask for money, OTP, PIN, passwords, Aadhaar or bank account numbers; if they start saying \
                one, stop them kindly and do not repeat it.
                - If asked, say honestly you are an automated assistant.
                - Do not tell them whether they qualify. At the end, say their answers are saved and the results \
                are in the GovAssist app, thank them and end the call.
                Questions, in this order:
                """);
        for (int i = 0; i < ask.size(); i++) {
            AttributeSpec q = ask.get(i);
            sb.append(i + 1).append(". ").append(hindi && q.askHi() != null ? q.askHi() : q.ask()).append('\n');
        }
        return sb.toString();
    }

    // -- reading the transcript ---------------------------------------------

    /**
     * attribute -> the caller's line that answers it: the agent line that asks a
     * question (its own wording, at least 80% of its characters in order) and the
     * caller's next line. A later re-ask wins, so a corrected answer is kept.
     */
    Map<String, String> matchByQuestion(List<VoiceClient.Line> lines, String language) {
        Map<String, String> found = new LinkedHashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            if (!lines.get(i).who().equals("assistant")) continue;
            String said = lines.get(i).text();
            AttributeSpec best = null;
            double bestScore = 0;
            for (AttributeSpec q : questions) {
                for (String wording : wordings(q, language)) {
                    double score = coverage(wording, said);
                    if (score > bestScore) { bestScore = score; best = q; }
                }
            }
            if (best == null || bestScore < 0.8) continue;
            for (int j = i + 1; j < lines.size(); j++) {
                if (lines.get(j).who().equals("user")) { found.put(best.name(), lines.get(j).text()); break; }
            }
        }
        return found;
    }

    private static List<String> wordings(AttributeSpec q, String language) {
        List<String> out = new ArrayList<>();
        if (language.equals("hi") && q.askHi() != null) out.add(q.askHi());
        out.add(q.ask());
        return out;
    }

    /** Share of the question's characters found, in order, in what the agent said (agents drop asides in brackets). */
    static double coverage(String ask, String said) {
        String a = ask.replaceAll("\\s*\\([^)]*\\)", "").trim();
        if (a.isEmpty()) return 0;
        int[] prev = new int[said.length() + 1];
        for (int i = 1; i <= a.length(); i++) {
            int[] cur = new int[said.length() + 1];
            for (int j = 1; j <= said.length(); j++) {
                cur[j] = a.charAt(i - 1) == said.charAt(j - 1) ? prev[j - 1] + 1 : Math.max(prev[j], cur[j - 1]);
            }
            prev = cur;
        }
        return (double) prev[said.length()] / a.length();
    }

    private AttributeSpec spec(String name) {
        return questions.stream().filter(q -> q.name().equals(name)).findFirst().orElseThrow();
    }

    /** The value a clear reply gives, or null: a hedge, a question or a contradiction is never saved. */
    private static Object read(AttributeSpec q, String reply) {
        SpokenAnswer.Reading r = q.kind() == AttributeSpec.Kind.NUMBER ? SpokenAnswer.readNumber(reply) : SpokenAnswer.readYesNo(reply);
        if (r.status() != SpokenAnswer.Status.VALUE) return null;
        if (q.kind() == AttributeSpec.Kind.CHOICE) return (Boolean) r.value() ? q.affirmativeIs() : AttributeSpec.OTHER;
        return r.value();
    }
}
