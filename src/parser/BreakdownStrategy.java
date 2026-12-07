package parser;

import java.util.List;
import model.TaskRequest;

/** Produces subtask requests for a big task (Strategy pattern). */
public interface BreakdownStrategy {
    List<TaskRequest> breakDown(String title, String description);
}
