package in.govassist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import in.govassist.dao.CallDao;
import in.govassist.dao.ConnectionFactory;
import in.govassist.dao.Db;
import in.govassist.dao.JdbcProfileDao;
import in.govassist.dao.JdbcUserDao;
import in.govassist.dao.JsonSchemeDao;
import in.govassist.dao.VoiceClient;
import in.govassist.model.CallRecord;
import in.govassist.model.Profile;
import in.govassist.service.CallService;
import in.govassist.service.ProfileService;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CallServiceTest {
    /** Records what would have been sent to Bland and plays back a canned call. */
    static final class FakeVoice implements VoiceClient {
        final List<String> tasks = new ArrayList<>();
        CallState state = new CallState(false, false, "in progress", List.of());
        RuntimeException failure;

        @Override public String startCall(String phone, String task, String language, int maxMinutes) {
            if (failure != null) throw failure;
            tasks.add(phone + "|" + language + "|" + task);
            return "call-" + tasks.size();
        }

        @Override public CallState getCall(String callId) { return state; }
    }

    private FakeVoice voice;
    private CallService calls;
    private CallService otherAccount;
    private ProfileService profiles;
    private Profile ramesh;

    @BeforeEach void setUp() {
        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        ConnectionFactory cf = () -> DriverManager.getConnection(url);
        Db.initSchema(cf);
        JsonSchemeDao schemes = new JsonSchemeDao();
        JdbcUserDao users = new JdbcUserDao(cf);
        profiles = new ProfileService(new JdbcProfileDao(cf), schemes, users.create("A", "a@x.in", "x").orElseThrow().id());
        ProfileService others = new ProfileService(new JdbcProfileDao(cf), schemes, users.create("B", "b@x.in", "x").orElseThrow().id());
        voice = new FakeVoice();
        calls = new CallService(voice, new CallDao(cf), profiles, schemes, 3);
        otherAccount = new CallService(voice, new CallDao(cf), others, schemes, 3);
        ramesh = profiles.create("Ramesh");
    }

    @Test void phoneNumbersAreNormalisedOrRejected() {
        assertEquals("+919599773843", CallService.normalizePhone("95997 73843"));
        assertEquals("+919599773843", CallService.normalizePhone("+91 95997-73843"));
        assertEquals("+919599773843", CallService.normalizePhone("09599773843"));
        for (String bad : new String[] {"12345", "5599773843", "+1 415 555 0100", ""}) {
            assertThrows(IllegalArgumentException.class, () -> CallService.normalizePhone(bad), bad);
        }
    }

    @Test void aHindiCallAsksOnlyUnansweredQuestionsInDevanagari() {
        profiles.saveAnswers(ramesh.id(), Map.of("age", 40.0));
        var pending = calls.pendingQuestions(ramesh.id());
        calls.placeCall(ramesh.id(), "Ramesh", "9599773843", "hi");
        String sent = voice.tasks.get(0);
        assertTrue(sent.startsWith("+919599773843|hi|"));
        assertFalse(sent.contains("आपकी उम्र कितनी है?"), "age is already answered");
        for (var q : pending) assertTrue(sent.contains(q.askHi()), q.name());
        assertTrue(sent.contains("Do not tell them whether they qualify"));
        assertEquals(CallService.MAX_QUESTIONS, sent.lines().filter(l -> l.matches("\\d+\\. .*")).count());
    }

    @Test void oneCallAtATimeAndAFailedRequestIsRecorded() {
        calls.placeCall(ramesh.id(), "Ramesh", "9599773843", "en");
        assertThrows(IllegalArgumentException.class, () -> calls.placeCall(ramesh.id(), "Ramesh", "9599773843", "en"));

        Profile sita = profiles.create("Sita");
        voice.failure = new VoiceClient.VoiceException("The Bland account is out of credit.");
        assertThrows(VoiceClient.VoiceException.class, () -> calls.placeCall(sita.id(), "Sita", "9599773843", "en"));
        assertEquals("failed", calls.history(sita.id()).get(0).status());
    }

    /** The transcript of a real Hindi callback (web app, 24 Nov): every answer must be saved. */
    @Test void aRealHindiTranscriptBecomesSavedAnswers() {
        calls.placeCall(ramesh.id(), "Ramesh", "9599773843", "hi");
        voice.state = new VoiceClient.CallState(true, true, "completed", List.of(
                line("assistant", "नमस्ते, क्या मैं रमेश जी से बात कर सकता हूँ?"),
                line("user", "हां,"),
                line("assistant", "धन्यवाद जी। सबसे पहले पूछना चाहूँगा, आपकी उम्र कितनी है?"),
                line("user", "पच्चीस लाल."),
                line("assistant", "तो आपकी उमर पच्चीस साल है, सही?"),
                line("user", "हां,"),
                line("assistant", "अच्छा जी। क्या आपका अपना बैंक या डाकघर खाता है?"),
                line("user", "हां,"),
                line("assistant", "समझ गया। क्या आपके नाम पर खेती की ज़मीन है?"),
                line("user", "हां,"),
                line("assistant", "क्या आपका परिवार ग़रीब है, यानी गरीबी रेखा से नीचे (BPL)?"),
                line("user", "पता नहीं"),
                line("assistant", "क्या आवेदन करने वाली एक महिला हैं?"),
                line("user", "नहीं.")));
        assertEquals(4, calls.sync(ramesh.id()));
        Map<String, Object> saved = profiles.answers(ramesh.id());
        assertEquals(25.0, saved.get("age"));
        assertEquals(true, saved.get("has_bank_or_post_office_account"));
        assertEquals(true, saved.get("owns_cultivable_land"));
        assertEquals(false, saved.get("is_woman"));
        assertFalse(saved.containsKey("household_is_bpl"), "'पता नहीं' is not an answer");
        CallRecord done = calls.history(ramesh.id()).get(0);
        assertEquals("completed", done.status());
        assertEquals("पता नहीं", done.heard().get("household_is_bpl"));
        assertEquals(0, calls.sync(ramesh.id()), "a processed call is not processed again");
    }

    @Test void answersTheWebsiteAlreadyReadAreSavedAfterValidation() {
        calls.placeCall(ramesh.id(), "Ramesh", "9599773843", "hi");
        voice.state = new VoiceClient.CallState(true, true, "completed", List.of(line("user", "हां")),
                Map.of("age", "पैंतीस", "made_up", "x"), Map.of("age", 35.0, "made_up", true));
        assertEquals(1, calls.sync(ramesh.id()));   // unknown attribute dropped, age kept
        assertEquals(35.0, profiles.answers(ramesh.id()).get("age"));
        assertEquals(Map.of("age", 35.0), calls.history(ramesh.id()).get(0).saved());
    }

    @Test void anUnansweredCallSavesNothing() {
        calls.placeCall(ramesh.id(), "Ramesh", "9599773843", "en");
        voice.state = new VoiceClient.CallState(true, false, "no-answer", List.of());
        assertEquals(0, calls.sync(ramesh.id()));
        assertEquals("not_answered", calls.history(ramesh.id()).get(0).status());
    }

    @Test void anotherAccountCannotCallOrSeeThisPerson() {
        assertThrows(IllegalArgumentException.class, () -> otherAccount.placeCall(ramesh.id(), "Ramesh", "9599773843", "en"));
        assertThrows(IllegalArgumentException.class, () -> otherAccount.history(ramesh.id()));
        assertTrue(voice.tasks.isEmpty());
    }

    private static VoiceClient.Line line(String who, String text) { return new VoiceClient.Line(who, text); }
}
