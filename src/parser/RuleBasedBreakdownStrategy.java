package parser;

import java.util.ArrayList;
import java.util.List;
import model.TaskRequest;

/** Offline breakdown: splits the title on "and" or commas. */
public final class RuleBasedBreakdownStrategy implements BreakdownStrategy {

    @Override
    public List<TaskRequest> breakDown(String title, String description) {
        String[] parts = title.split("\\s+and\\s+|,");
        List<TaskRequest> out = new ArrayList<>();
        for (String part : parts) {
            String subTitle = part.trim();
            if (!subTitle.isEmpty()) {
                out.add(new TaskRequest(subTitle, "Subtask of: " + title.trim(), "false", null, null));
            }
        }
        if (out.isEmpty()) {
            out.add(new TaskRequest(title.trim(),
                    description == null || description.isBlank() ? title.trim() : description,
                    "false", null, null));
        }
        return out;
    }
}
