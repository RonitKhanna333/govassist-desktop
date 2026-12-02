package in.govassist.dao;

import java.util.List;
import java.util.Map;

/** A phone-call provider. Failures are {@link VoiceException}s with a message fit to show a user. */
public interface VoiceClient {
    /** One line of a call transcript; who is "user" (the person called) or "assistant". */
    record Line(String who, String text) {}

    /**
     * finished: the call has ended for good. answered: a person, not voicemail, picked up.
     * heard/answers: what the provider already read from the call, or null to read the transcript here.
     */
    record CallState(boolean finished, boolean answered, String status, List<Line> transcript,
                     Map<String, String> heard, Map<String, Object> answers) {
        public CallState(boolean finished, boolean answered, String status, List<Line> transcript) {
            this(finished, answered, status, transcript, null, null);
        }
    }

    /** Places the call and returns the provider's call id. */
    String startCall(String phone, String task, String language, int maxMinutes);

    CallState getCall(String callId);

    /** True when {@link #signIn} must succeed before a call can be placed. */
    default boolean needsSignIn() { return false; }

    default void signIn(String phone, String password) { }

    class VoiceException extends RuntimeException {
        public VoiceException(String message) { super(message); }
    }
}
