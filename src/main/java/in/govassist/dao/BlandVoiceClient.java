package in.govassist.dao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Bland AI's call API over the JDK HTTP client. No webhook: a desktop app has
 * no public address for Bland to call back, so finished calls are fetched
 * with {@link #getCall}. The key comes from BLAND_API_KEY and is never logged.
 */
public final class BlandVoiceClient implements VoiceClient {
    private static final String BASE = "https://api.bland.ai/v1/calls";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> FINISHED = Set.of("completed", "failed", "busy", "no-answer", "canceled");

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String apiKey;
    private final String voice;

    /** voice: a Bland voice id, or null for Bland's default. */
    public BlandVoiceClient(String apiKey, String voice) {
        this.apiKey = apiKey;
        this.voice = voice;
    }

    @Override public String startCall(String phone, String task, String language, int maxMinutes) {
        ObjectNode body = JSON.createObjectNode();
        body.put("phone_number", phone);
        body.put("task", task);
        body.put("language", language.equals("hi") ? "hi" : "en-IN");
        body.put("max_duration", maxMinutes);
        body.put("record", false);
        body.put("wait_for_greeting", true);   // people answer "hello?"; talking over them sounds like a robocall
        if (voice != null && !voice.isBlank()) body.put("voice", voice);
        JsonNode reply = send(HttpRequest.newBuilder(URI.create(BASE))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())), "place the call");
        String id = reply.path("call_id").asText("");
        if (id.isEmpty()) throw new VoiceException("The calling service did not return a call id.");
        return id;
    }

    @Override public CallState getCall(String callId) {
        JsonNode call = send(HttpRequest.newBuilder(URI.create(BASE + "/" + URLEncoder.encode(callId, StandardCharsets.UTF_8)))
                .GET(), "fetch the call");
        String status = call.path("status").asText("");
        boolean finished = call.path("completed").asBoolean(false) || FINISHED.contains(status);
        String answeredBy = call.path("answered_by").asText("");
        boolean answered = finished && !Set.of("failed", "busy", "no-answer", "canceled").contains(status)
                && !answeredBy.equals("voicemail") && !answeredBy.equals("no-answer");
        List<Line> lines = new ArrayList<>();
        for (JsonNode t : call.path("transcripts")) {
            String who = t.path("user").asText("");
            String text = t.path("text").asText("").trim();
            if (!text.isEmpty() && (who.equals("user") || who.equals("assistant"))) lines.add(new Line(who, text));
        }
        return new CallState(finished, answered, status.isEmpty() ? (finished ? "completed" : "in progress") : status, lines);
    }

    private JsonNode send(HttpRequest.Builder request, String what) {
        HttpResponse<String> response;
        try {
            response = http.send(request.timeout(Duration.ofSeconds(30))
                    .header("authorization", apiKey)
                    .header("Content-Type", "application/json").build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new VoiceException("Could not reach the calling service. Check your internet connection.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new VoiceException("Cancelled.");
        }
        int status = response.statusCode();
        if (status == 401) throw new VoiceException("The Bland API key was rejected. Check BLAND_API_KEY.");
        if (status == 402) throw new VoiceException("The Bland account is out of credit.");
        if (status == 429) throw new VoiceException("The calling service is busy. Try again in a minute.");
        if (status / 100 != 2) throw new VoiceException("Could not " + what + " (HTTP " + status + ").");
        try {
            return JSON.readTree(response.body());
        } catch (IOException e) {
            throw new VoiceException("The calling service sent a reply that could not be read.");
        }
    }
}
