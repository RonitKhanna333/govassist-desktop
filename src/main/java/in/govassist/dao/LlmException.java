package in.govassist.dao;

/** A failure talking to the AI service, with a message that can be shown as-is. */
public class LlmException extends RuntimeException {
    public LlmException(String message) { super(message); }
}
