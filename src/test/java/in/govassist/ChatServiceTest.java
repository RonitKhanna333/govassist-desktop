package in.govassist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import in.govassist.dao.GroqLlmClient;
import in.govassist.dao.JsonSchemeDao;
import in.govassist.model.ChatReply;
import in.govassist.service.ChatService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

class ChatServiceTest {
    private static final JsonSchemeDao SCHEMES = new JsonSchemeDao();

    private static ChatService replying(String reply) {
        return new ChatService((system, user) -> {
            assertTrue(user.contains("[pm-kisan/pmkisan-benefit]"), "every scheme's clauses are sent as facts");
            return reply;
        }, SCHEMES);
    }

    @Test void aCitedAnswerKeepsItsClauses() {
        ChatReply r = replying("Sure! ```json\n{\"known\": true, \"answer\": \"PM-KISAN pays Rs. 6000 a year.\", "
                + "\"used\": [\"pm-kisan/pmkisan-benefit\", \"pm-kisan/pmkisan-benefit\"]}\n```").ask("How much?");
        assertTrue(r.grounded());
        assertEquals("PM-KISAN pays Rs. 6000 a year.", r.answer());
        assertEquals(1, r.citations().size());
        assertEquals("pmkisan-benefit", r.citations().get(0).id());
    }

    @Test void anAnswerThatCitesNothingRealIsReplacedByNotFound() {
        for (String reply : new String[] {
                "{\"known\": true, \"answer\": \"Rs. 9000\", \"used\": [\"pm-kisan/made-up\"]}",
                "{\"known\": true, \"answer\": \"Rs. 9000\", \"used\": []}",
                "{\"known\": false, \"answer\": \"\", \"used\": []}",
                "I think it is Rs. 9000.",
                ""}) {
            ChatReply r = replying(reply).ask("How much?");
            assertFalse(r.grounded(), reply);
            assertEquals(ChatService.NOT_FOUND, r.answer());
            assertTrue(r.citations().isEmpty());
        }
    }

    @Test void rejectsEmptyAndOverlongQuestions() {
        ChatService chat = replying("{}");
        assertThrows(IllegalArgumentException.class, () -> chat.ask("  "));
        assertThrows(IllegalArgumentException.class, () -> chat.ask("x".repeat(501)));
    }

    /** Spends a little Groq quota: mvn test -Dtest=ChatServiceTest -Dchat.live=true */
    @Test @EnabledIfSystemProperty(named = "chat.live", matches = "true")
    @EnabledIfEnvironmentVariable(named = "GROQ_API_KEY", matches = ".+")
    void liveGroqAnswerIsGrounded() {
        ChatService chat = new ChatService(new GroqLlmClient(System.getenv("GROQ_API_KEY"), "openai/gpt-oss-120b"), SCHEMES);
        ChatReply r = chat.ask("Which schemes give a pension, and how much?");
        System.out.println("LIVE: " + r.answer() + "  cites=" + r.citations().size());
        assertTrue(r.grounded());
        assertFalse(r.citations().isEmpty());
    }
}
