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

/**
 * Groq's OpenAI-compatible chat endpoint, over the JDK's own HTTP client.
 * The key is read from GROQ_API_KEY by the caller and is never logged.
 */
public final class GroqLlmClient implements LlmClient {
    private static final URI ENDPOINT = URI.create("https://api.groq.com/openai/v1/chat/completions");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String apiKey;
    private final String model;

    public GroqLlmClient(String apiKey, String model) {
        this.apiKey = apiKey;
        this.model = model;
    }

    @Override public String complete(String system, String user) {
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
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new LlmException("Could not reach the AI service. Check your internet connection.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("The question was cancelled.");
        }
        int status = response.statusCode();
        if (status == 401) throw new LlmException("The Groq API key was rejected. Check GROQ_API_KEY.");
        if (status == 429) throw new LlmException("The AI service is busy right now. Try again in a minute.");
        if (status / 100 != 2) throw new LlmException("The AI service returned an error (HTTP " + status + ").");
        try {
            JsonNode content = JSON.readTree(response.body()).path("choices").path(0).path("message").path("content");
            if (!content.isTextual()) throw new LlmException("The AI service sent an empty reply.");
            return content.asText();
        } catch (IOException e) {
            throw new LlmException("The AI service sent a reply that could not be read.");
        }
    }
}
