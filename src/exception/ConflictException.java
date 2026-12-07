package exception;

/** 422 CONFLICT: e.g. an idempotency key reused with a different request. */
public class ConflictException extends ApiException {
    public ConflictException(String message) { super(422, "CONFLICT", message); }
}
