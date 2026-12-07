package model;

/** Structured result of parsing plain English: title, description, dueDate and an optional recurrence. */
public final class ParsedTask {
    private final String title;
    private final String description;
    private final String dueDate;
    private final String recurrence;

    public ParsedTask(String title, String description, String dueDate, String recurrence) {
        this.title = title;
        this.description = description;
        this.dueDate = dueDate;
        this.recurrence = recurrence;
    }

    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getDueDate() { return dueDate; }
    public String getRecurrence() { return recurrence; }

    /** Converts to a raw TaskRequest so it goes through the same validation as any other input. */
    public TaskRequest toTaskRequest() {
        TaskRequest req = new TaskRequest(title, description, "false", dueDate, null);
        req.setRecurrence(recurrence);
        return req;
    }
}
