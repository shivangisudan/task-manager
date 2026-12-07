package model;

/**
 * Plain carrier for raw input. Every field is a String so that the
 * service layer's validation decides what is acceptable.
 */
public class TaskRequest {
    private String title;
    private String description;
    private String completed;
    private String dueDate;
    private String priority;
    private String recurrence;

    public TaskRequest() {}

    public TaskRequest(String title, String description, String completed, String dueDate, String priority) {
        this.title = title;
        this.description = description;
        this.completed = completed;
        this.dueDate = dueDate;
        this.priority = priority;
    }

    public String getTitle() { return title; }
    public void setTitle(String v) { this.title = v; }
    public String getDescription() { return description; }
    public void setDescription(String v) { this.description = v; }
    public String getCompleted() { return completed; }
    public void setCompleted(String v) { this.completed = v; }
    public String getDueDate() { return dueDate; }
    public void setDueDate(String v) { this.dueDate = v; }
    public String getPriority() { return priority; }
    public void setPriority(String v) { this.priority = v; }
    public String getRecurrence() { return recurrence; }
    public void setRecurrence(String v) { this.recurrence = v; }

    /** Stable fingerprint used to detect the same logical request. */
    public String fingerprint() {
        return String.join("|",
                String.valueOf(title), String.valueOf(description),
                String.valueOf(completed), String.valueOf(dueDate),
                String.valueOf(priority), String.valueOf(recurrence));
    }
}
