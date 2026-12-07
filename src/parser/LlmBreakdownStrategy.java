package parser;

import exception.BadGatewayException;
import java.util.ArrayList;
import java.util.List;
import model.TaskRequest;

/**
 * Asks the model for subtasks in a fixed format — one per line as
 * title|description — and parses the reply with plain String methods.
 */
public final class LlmBreakdownStrategy implements BreakdownStrategy {

    private final LlmClient llm;

    public LlmBreakdownStrategy(LlmClient llm) {
        this.llm = llm;
    }

    @Override
    public List<TaskRequest> breakDown(String title, String description) {
        String prompt = buildPrompt(title, description);
        String reply = llm.complete(prompt);
        List<TaskRequest> out = new ArrayList<>();
        for (String line : LlmTaskParser.stripFences(reply).split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            trimmed = trimmed.replaceFirst("^[-*\\d.\\)]\\s*", "");
            String[] parts = trimmed.split("\\|", 2);
            String subTitle = parts[0].trim();
            String subDesc = parts.length > 1 ? parts[1].trim() : "";
            if (subTitle.isEmpty()) {
                throw new BadGatewayException("LLM returned a subtask with an empty title");
            }
            if (subDesc.isEmpty()) {
                subDesc = subTitle;
            }
            out.add(new TaskRequest(subTitle, subDesc, "false", null, null));
        }
        if (out.isEmpty()) {
            throw new BadGatewayException("LLM returned no subtasks");
        }
        return out;
    }

    /** The breakdown prompt, kept in one place so it is easy to review. */
    public static String buildPrompt(String title, String description) {
        return """
                Break this task into 3 to 7 concrete subtasks.
                Reply with ONLY plain text, one subtask per line, exactly in this format:
                Subtask title | short description
                No numbering, no bullets, no extra commentary.
                Task: %s
                Details: %s
                """.formatted(title, description == null ? "" : description);
    }
}
