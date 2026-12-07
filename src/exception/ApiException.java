package exception;

import java.util.List;

/** Base exception: carries an HTTP-style status code and a stable error code. */
public class ApiException extends RuntimeException {
    private final int statusCode;
    private final String errorCode;

    public ApiException(int statusCode, String errorCode, String message) {
        super(message);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
    }

    public int getStatusCode() { return statusCode; }
    public String getErrorCode() { return errorCode; }

    /** Field-level issues, when the exception carries any. */
    public List<FieldIssue> getDetails() { return List.of(); }

    /** One field problem: {"field": "title", "issue": "must not be empty"}. */
    public record FieldIssue(String field, String issue) {}
}
