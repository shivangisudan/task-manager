package api;

import exception.ApiException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the one consistent error shape in a single place:
 * {"error": {"code": "...", "message": "...", "details": [{"field": "...", "issue": "..."}]}}
 * Code and message are always strings.
 */
public final class ErrorResponseFactory {

    private ErrorResponseFactory() {}

    public static ApiResponse from(ApiException e) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", e.getErrorCode());
        error.put("message", e.getMessage());
        List<Map<String, String>> details = new ArrayList<>();
        for (ApiException.FieldIssue issue : e.getDetails()) {
            Map<String, String> d = new LinkedHashMap<>();
            d.put("field", issue.field());
            d.put("issue", issue.issue());
            details.add(d);
        }
        error.put("details", details);
        return new ApiResponse(e.getStatusCode(), Map.of("error", error));
    }

    /** 500 for anything that is not an ApiException. */
    public static ApiResponse fromUnexpected(Exception e) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", "INTERNAL_ERROR");
        error.put("message", "Something went wrong");
        error.put("details", List.of());
        return new ApiResponse(500, Map.of("error", error));
    }
}
