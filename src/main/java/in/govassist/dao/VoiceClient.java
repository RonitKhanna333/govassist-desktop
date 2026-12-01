package in.govassist.dao;

import java.util.List;

/** A phone-call provider. Failures are {@link VoiceException}s with a message fit to show a user. */
public interface VoiceClient {
    /** One line of a call transcript; who is "user" (the person called) or "assistant". */
    record Line(String who, String text) {}

    /** finished: the call has ended for good. answered: a person, not voicemail, picked up. */
    record CallState(boolean finished, boolean answered, String status, List<Line> transcript) {}

    /** Places the call and returns the provider's call id. */
    String startCall(String phone, String task, String language, int maxMinutes);

    CallState getCall(String callId);

    class VoiceException extends RuntimeException {
        public VoiceException(String message) { super(message); }
    }
}
