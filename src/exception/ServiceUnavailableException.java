package exception;

/** 503 SERVICE_UNAVAILABLE: the LLM is not configured (no API key). */
public class ServiceUnavailableException extends ApiException {
    public ServiceUnavailableException(String message) { super(503, "SERVICE_UNAVAILABLE", message); }
}
