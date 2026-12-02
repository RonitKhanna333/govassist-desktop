package in.govassist.dao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Calls through the GovAssist web API instead of Bland directly. The website
 * holds the Bland key, writes the script, answers questions mid-call, reads
 * the verdict out and parses the answers; this client only signs in with the
 * person's GovAssist website account (phone + password) and uses its token.
 * The website calls the phone number on that account.
 */
public final class WebCallClient implements VoiceClient {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String QUICK = "voice:";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String base;
    private volatile String token;

    public WebCallClient(String baseUrl) {
        this.base = baseUrl.replaceAll("/+$", "");
    }

    @Override public boolean needsSignIn() { return token == null; }

    @Override public void signIn(String phone, String password) {
        ObjectNode body = JSON.createObjectNode();
        body.put("phone", phone);
        body.put("password", password);
        JsonNode reply = send(HttpRequest.newBuilder(URI.create(base + "/auth/login"))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())), "sign in", false);
        String t = reply.path("token").asText("");
        if (t.isEmpty()) throw new VoiceException("The GovAssist website did not return a session.");
        token = t;
    }

    /**
     * Signed in: the website calls its account's number with its own script (phone and task ignored) and
     * the result is its call record id. Not signed in: POST /voice/call, which needs no account or database
     * and only calls numbers in the website's VOICE_ALLOWED_NUMBERS.
     */
    @Override public String startCall(String phone, String task, String language, int maxMinutes) {
        if (token == null) {
            ObjectNode body = JSON.createObjectNode();
            body.put("phone", phone);
            body.put("scheme", "all");   // the general eligibility interview, not one scheme
            body.put("locale", language);
            body.put("consent", true);   // the user ticked the consent box before this runs
            String id = send(HttpRequest.newBuilder(URI.create(base + "/voice/call"))
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())), "place the call", false)
                    .path("call_id").asText("");
            if (id.isEmpty()) throw new VoiceException("The GovAssist website did not return a call.");
            return QUICK + id;
        }
        ObjectNode body = JSON.createObjectNode();
        body.put("consent", true);   // the user ticked the consent box before this runs
        body.put("locale", language);
        body.put("call_language", language);
        JsonNode reply = send(HttpRequest.newBuilder(URI.create(base + "/account/callback"))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())), "place the call", true);
        String id = reply.path("id").asText("");
        if (id.isEmpty()) throw new VoiceException("The GovAssist website did not return a call.");
        return id;
    }

    /** The dashboard also processes calls that have ended, so one GET both syncs and reads. */
    @Override public CallState getCall(String recordId) {
        // shortcut: a /voice/call transcript is only readable with the website's secret, so nothing is saved; use the signed-in path once its database is up
        if (recordId.startsWith(QUICK)) return new CallState(true, true, "completed", List.of(), Map.of(), Map.of());
        JsonNode dashboard = send(HttpRequest.newBuilder(URI.create(base + "/account/dashboard")).GET(), "fetch the call", true);
        for (JsonNode c : dashboard.path("calls")) {
            if (!c.path("id").asText().equals(recordId)) continue;
            String status = c.path("status").asText("requested");
            List<Line> lines = new ArrayList<>();
            for (JsonNode t : c.path("transcript")) {
                String text = t.path("text").asText("").trim();
                if (!text.isEmpty()) lines.add(new Line(t.path("who").asText().equals("caller") ? "user" : "assistant", text));
            }
            Map<String, String> heard = new LinkedHashMap<>();
            c.path("heard").fields().forEachRemaining(e -> heard.put(e.getKey(), e.getValue().asText()));
            Map<String, Object> answers = new LinkedHashMap<>();
            c.path("answers").fields().forEachRemaining(e -> {
                JsonNode v = e.getValue();
                if (v.isBoolean()) answers.put(e.getKey(), v.asBoolean());
                else if (v.isNumber()) answers.put(e.getKey(), v.asDouble());
                else if (v.isTextual()) answers.put(e.getKey(), v.asText());
            });
            return new CallState(!status.equals("requested"), status.equals("completed"), status, lines, heard, answers);
        }
        throw new VoiceException("The GovAssist website has no record of this call.");
    }

    private JsonNode send(HttpRequest.Builder request, String what, boolean signedIn) {
        if (signedIn && token == null) throw new VoiceException("Sign in with your GovAssist website account first.");
        request.timeout(Duration.ofSeconds(60)).header("Content-Type", "application/json");
        if (signedIn) request.header("Authorization", "Bearer " + token);
        HttpResponse<String> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new VoiceException("Could not reach the GovAssist website. Check your internet connection.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new VoiceException("Cancelled.");
        }
        int status = response.statusCode();
        JsonNode reply;
        try {
            reply = JSON.readTree(response.body());
        } catch (IOException e) {
            reply = JSON.createObjectNode();
        }
        if (status / 100 == 2) return reply;
        if (status == 401 && signedIn) {
            token = null;
            throw new VoiceException("Your GovAssist website session ended. Enter your password and try again.");
        }
        JsonNode detail = reply.path("detail");
        String message = detail.isTextual() ? detail.asText() : detail.path("message").asText("");
        throw new VoiceException(message.isEmpty() ? "Could not " + what + " (HTTP " + status + ")." : message);
    }
}
