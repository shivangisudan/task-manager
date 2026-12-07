package parser;

import exception.BadGatewayException;
import java.util.Map;
import model.ParsedTask;

/**
 * Asks the model to reply with only JSON, then reads the reply with
 * SimpleJson and builds a ParsedTask. The prompt includes today's date so
 * relative dates like "next Friday" resolve correctly.
 */
public final class LlmTaskParser implements TaskParser {

    private final LlmClient llm;

    public LlmTaskParser(LlmClient llm) {
        this.llm = llm;
    }

    @Override
    public ParsedTask parse(String text, String today) {
        String prompt = buildPrompt(text, today);
        String reply = llm.complete(prompt);
        Map<String, Object> json;
        try {
            json = SimpleJson.parseObject(stripFences(reply));
        } catch (IllegalArgumentException e) {
            throw new BadGatewayException("LLM reply was not valid JSON: " + e.getMessage());
        }
        return new ParsedTask(
                asString(json.get("title")),
                asString(json.get("description")),
                asString(json.get("dueDate")),
                asString(json.get("recurrence")));
    }

    /** The task-creation prompt, kept in one place so it is easy to review. */
    public static String buildPrompt(String text, String today) {
        return """
                Convert this plain-English request into one structured task.
                Reply with ONLY a JSON object, no markdown fences, with keys:
                  "title" (short string, required),
                  "description" (string, may be empty),
                  "dueDate" (ISO date yyyy-MM-dd or null),
                  "priority" ("LOW", "MEDIUM" or "HIGH"),
                  "recurrence" (short string like "every month" or null).
                Today is %s. Request: %s
                """.formatted(today, text);
    }

    static String stripFences(String reply) {
        String t = reply.trim();
        if (t.startsWith("```")) {
            int firstNl = t.indexOf('\n');
            if (firstNl > 0) t = t.substring(firstNl + 1);
            if (t.endsWith("```")) t = t.substring(0, t.length() - 3);
        }
        return t.trim();
    }

    static String asString(Object o) {
        return o == null ? null : o.toString();
    }
}
