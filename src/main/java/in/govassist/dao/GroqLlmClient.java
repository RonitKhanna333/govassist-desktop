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
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Groq's OpenAI-compatible chat endpoint, over the JDK's own HTTP client.
 * The key is read from GROQ_API_KEY by the caller and is never logged.
 *
 * <p>Free-tier limits are per model and per minute. On a 429 the client waits
 * once if Groq says the wait is short, then tries the smaller fallback model,
 * which has its own budget, before giving up.
 */
public final class GroqLlmClient implements LlmClient {
    public static final String FALLBACK_MODEL = "openai/gpt-oss-20b";
    private static final URI ENDPOINT = URI.create("https://api.groq.com/openai/v1/chat/completions");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final long MAX_WAIT_SECONDS = 8;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String apiKey;
    private final Set<String> models = new LinkedHashSet<>();

    public GroqLlmClient(String apiKey, String model) {
        this.apiKey = apiKey;
        models.add(model);
        models.add(FALLBACK_MODEL);
    }

    @Override public String complete(String system, String user) {
        long waitHint = -1;
        for (String model : models) {
            for (int attempt = 0; attempt < 2; attempt++) {
                HttpResponse<String> response = send(model, system, user);
                int status = response.statusCode();
                if (status == 429) {
                    waitHint = retryAfter(response);
                    if (attempt == 0 && waitHint >= 0 && waitHint <= MAX_WAIT_SECONDS) {
                        sleep(waitHint);
                        continue;   // same model, once, after Groq's short wait
                    }
                    break;          // next model
                }
                if (status == 401) throw new LlmException("The Groq API key was rejected. Check GROQ_API_KEY.");
                if (status / 100 != 2) throw new LlmException("The AI service returned an error (HTTP " + status + ").");
                return content(response.body());
            }
        }
        throw new LlmException("The AI service is busy (free-tier limit). Try again in "
                + (waitHint > 0 ? waitHint + " seconds." : "a minute."));
    }

    private HttpResponse<String> send(String model, String system, String user) {
        ObjectNode body = JSON.createObjectNode();
        body.put("model", model);
        body.put("temperature", 0.2);
        body.putArray("messages")
                .add(JSON.createObjectNode().put("role", "system").put("content", system))
                .add(JSON.createObjectNode().put("role", "user").put("content", user));
        HttpRequest request = HttpRequest.newBuilder(ENDPOINT)
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new LlmException("Could not reach the AI service. Check your internet connection.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("The question was cancelled.");
        }
    }

    /** Seconds Groq asks us to wait, or -1 if it did not say. */
    private static long retryAfter(HttpResponse<String> response) {
        return response.headers().firstValue("retry-after").map(v -> {
            try {
                return (long) Math.ceil(Double.parseDouble(v.trim()));
            } catch (NumberFormatException e) {
                return -1L;
            }
        }).orElse(-1L);
    }

    private static void sleep(long seconds) {
        try {
            Thread.sleep(seconds * 1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("The question was cancelled.");
        }
    }

    private static String content(String body) {
        try {
            JsonNode content = JSON.readTree(body).path("choices").path(0).path("message").path("content");
            if (!content.isTextual()) throw new LlmException("The AI service sent an empty reply.");
            return content.asText();
        } catch (IOException e) {
            throw new LlmException("The AI service sent a reply that could not be read.");
        }
    }
}
