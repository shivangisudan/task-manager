package api;

import java.util.List;
import java.util.Map;

/**
 * Every public operation returns an ApiResponse: a status code
 * (200, 201, 400, 404, 422, 502, 503) and a JSON-style body.
 */
public final class ApiResponse {
    private final int statusCode;
    private final Object body;

    public ApiResponse(int statusCode, Object body) {
        this.statusCode = statusCode;
        this.body = body;
    }

    public static ApiResponse ok(Object body) { return new ApiResponse(200, body); }
    public static ApiResponse created(Object body) { return new ApiResponse(201, body); }

    public int getStatusCode() { return statusCode; }
    public Object getBody() { return body; }

    public boolean isSuccess() { return statusCode >= 200 && statusCode < 300; }

    /** Renders the response as a JSON-style string. */
    public String toJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"status\":").append(statusCode).append(",\"body\":");
        writeValue(sb, body);
        sb.append("}");
        return sb.toString();
    }

    static void writeValue(StringBuilder sb, Object value) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String s) {
            sb.append('"').append(escape(s)).append('"');
        } else if (value instanceof Number || value instanceof Boolean) {
            sb.append(value);
        } else if (value instanceof Map<?, ?> map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                sb.append('"').append(escape(String.valueOf(e.getKey()))).append("\":");
                writeValue(sb, e.getValue());
            }
            sb.append('}');
        } else if (value instanceof List<?> list) {
            sb.append('[');
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) sb.append(',');
                writeValue(sb, list.get(i));
            }
            sb.append(']');
        } else {
            sb.append('"').append(escape(String.valueOf(value))).append('"');
        }
    }

    static String escape(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.toString();
    }

    @Override
    public String toString() { return toJson(); }
}
