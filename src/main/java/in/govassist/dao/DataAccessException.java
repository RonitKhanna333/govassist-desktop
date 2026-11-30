package in.govassist.dao;

/** Wraps checked SQL and IO failures so callers need no try/catch noise. */
public class DataAccessException extends RuntimeException {
    public DataAccessException(String message, Throwable cause) { super(message, cause); }
}
