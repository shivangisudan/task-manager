package exception;

/** 502 BAD_GATEWAY: the LLM failed, timed out, or returned unusable output. */
public class BadGatewayException extends ApiException {
    public BadGatewayException(String message) { super(502, "BAD_GATEWAY", message); }
}
