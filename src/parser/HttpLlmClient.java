package parser;

import exception.BadGatewayException;
import exception.ServiceUnavailableException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Calls an LLM provider over HTTP. The key is read with
 * System.getenv("LLM_API_KEY"); LLM_PROVIDER selects "anthropic" (default)
 * or "gemini", and LLM_MODEL overrides the model id. Never commit a key.
 */
public final class HttpLlmClient implements LlmClient {

    public static final String KEY_ENV = "LLM_API_KEY";

    private final String apiKey;
    private final String provider;
    private final String model;
    private final HttpClient http;

    public HttpLlmClient() {
        this(System.getenv(KEY_ENV), System.getenv("LLM_PROVIDER"), System.getenv("LLM_MODEL"));
    }

    public HttpLlmClient(String apiKey, String provider, String model) {
        this.apiKey = apiKey;
        this.provider = provider == null || provider.isBlank() ? "anthropic" : provider.trim().toLowerCase();
        this.model = model;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    /** True when an API key is configured. */
    public static boolean hasApiKey() {
        String key = System.getenv(KEY_ENV);
        return key != null && !key.isBlank();
    }

    @Override
    public String complete(String prompt) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new ServiceUnavailableException("No LLM API key configured (set " + KEY_ENV + ")");
        }
        try {
            return switch (provider) {
                case "anthropic" -> callAnthropic(prompt);
                case "gemini" -> callGemini(prompt);
                default -> throw new BadGatewayException("Unknown LLM provider: " + provider);
            };
        } catch (IOException e) {
            throw new BadGatewayException("LLM call failed: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BadGatewayException("LLM call interrupted");
        }
    }

    private String callAnthropic(String prompt) throws IOException, InterruptedException {
        String m = model != null && !model.isBlank() ? model : "claude-sonnet-4-5";
        String body = "{\"model\":\"" + m + "\",\"max_tokens\":1024,"
                + "\"messages\":[{\"role\":\"user\",\"content\":" + jsonString(prompt) + "}]}";
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://api.anthropic.com/v1/messages"))
                .timeout(Duration.ofSeconds(45))
                .header("content-type", "application/json")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new BadGatewayException("Anthropic returned HTTP " + resp.statusCode());
        }
        Map<String, Object> parsed = SimpleJson.parseObject(resp.body());
        Object content = parsed.get("content");
        if (content instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> block) {
            Object text = block.get("text");
            if (text != null) return text.toString();
        }
        throw new BadGatewayException("Anthropic reply had no text content");
    }

    private String callGemini(String prompt) throws IOException, InterruptedException {
        String m = model != null && !model.isBlank() ? model : "gemini-2.0-flash";
        String body = "{\"contents\":[{\"parts\":[{\"text\":" + jsonString(prompt) + "}]}]}";
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models/"
                        + m + ":generateContent?key=" + apiKey))
                .timeout(Duration.ofSeconds(45))
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new BadGatewayException("Gemini returned HTTP " + resp.statusCode());
        }
        Map<String, Object> parsed = SimpleJson.parseObject(resp.body());
        Object candidates = parsed.get("candidates");
        if (candidates instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> cand) {
            Object content = cand.get("content");
            if (content instanceof Map<?, ?> c && c.get("parts") instanceof List<?> parts
                    && !parts.isEmpty() && parts.get(0) instanceof Map<?, ?> part) {
                Object text = part.get("text");
                if (text != null) return text.toString();
            }
        }
        throw new BadGatewayException("Gemini reply had no text content");
    }

    static String jsonString(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.append('"').toString();
    }
}
