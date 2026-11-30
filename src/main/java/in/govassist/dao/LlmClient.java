package in.govassist.dao;

/** A chat model behind an API. Implementations throw {@link LlmException} with a message fit to show a user. */
public interface LlmClient {
    String complete(String system, String user);
}
