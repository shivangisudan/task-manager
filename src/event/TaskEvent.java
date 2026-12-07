package event;

import java.time.LocalDateTime;
import model.Task;

/** Something that happened to a task. */
public final class TaskEvent {
    public enum Type { CREATED, UPDATED, COMPLETED, DELETED }

    private final Type type;
    private final Task task;
    private final LocalDateTime at;

    public TaskEvent(Type type, Task task) {
        this.type = type;
        this.task = task;
        this.at = LocalDateTime.now();
    }

    public Type getType() { return type; }
    public Task getTask() { return task; }
    public LocalDateTime getAt() { return at; }

    @Override
    public String toString() {
        return "[" + at + "] " + type + " -> task " + task.getId() + " (" + task.getTitle() + ")";
    }
}
