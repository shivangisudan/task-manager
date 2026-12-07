package exception;

import java.util.List;

/** 400 VALIDATION_ERROR: collects field issues so one request can report several problems. */
public class ValidationException extends ApiException {
    private final List<FieldIssue> details;

    public ValidationException(List<FieldIssue> details) {
        super(400, "VALIDATION_ERROR", "Validation failed");
        this.details = List.copyOf(details);
    }

    public ValidationException(String field, String issue) {
        this(List.of(new FieldIssue(field, issue)));
    }

    @Override
    public List<FieldIssue> getDetails() { return details; }
}
