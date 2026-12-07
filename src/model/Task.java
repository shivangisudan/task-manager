package model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Immutable task. All fields are private final, there are no setters,
 * and instances are created only through the Builder
 * (title, description and completed are required; the rest are optional).
 */
public final class Task {
    private final int id;
    private final String title;
    private final String description;
    private final boolean completed;
    private final LocalDate dueDate;
    private final Priority priority;
    private final Integer parentId;
    private final String recurrence;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    private Task(Builder b) {
        this.id = b.id;
        this.title = b.title;
        this.description = b.description;
        this.completed = b.completed;
        this.dueDate = b.dueDate;
        this.priority = b.priority;
        this.parentId = b.parentId;
        this.recurrence = b.recurrence;
        this.createdAt = b.createdAt;
        this.updatedAt = b.updatedAt;
    }

    public int getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public boolean isCompleted() { return completed; }
    public LocalDate getDueDate() { return dueDate; }
    public Priority getPriority() { return priority; }
    public Integer getParentId() { return parentId; }
    public String getRecurrence() { return recurrence; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    /** True when this task is itself a subtask. */
    public boolean isSubtask() { return parentId != null; }

    /** Returns a copy marked completed, with a fresh updatedAt. */
    public Task markCompleted() {
        return toBuilder().completed(true).updatedAt(LocalDateTime.now()).build();
    }

    /** Returns a builder pre-filled with this task's values. */
    public Builder toBuilder() {
        return new Builder(id, title, description, completed)
                .dueDate(dueDate).priority(priority).parentId(parentId)
                .recurrence(recurrence).createdAt(createdAt).updatedAt(updatedAt);
    }

    @Override
    public String toString() {
        return "Task{id=" + id + ", title='" + title + "', completed=" + completed
                + ", dueDate=" + dueDate + ", priority=" + priority + ", parentId=" + parentId + "}";
    }

    public static final class Builder {
        private final int id;
        private final String title;
        private final String description;
        private boolean completed;
        private LocalDate dueDate;
        private Priority priority = Priority.MEDIUM;
        private Integer parentId;
        private String recurrence;
        private LocalDateTime createdAt = LocalDateTime.now();
        private LocalDateTime updatedAt = LocalDateTime.now();

        public Builder(int id, String title, String description, boolean completed) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.completed = completed;
        }

        public Builder completed(boolean v) { this.completed = v; return this; }
        public Builder dueDate(LocalDate v) { this.dueDate = v; return this; }
        public Builder priority(Priority v) { this.priority = v == null ? Priority.MEDIUM : v; return this; }
        public Builder parentId(Integer v) { this.parentId = v; return this; }
        public Builder recurrence(String v) { this.recurrence = v; return this; }
        public Builder createdAt(LocalDateTime v) { this.createdAt = v; return this; }
        public Builder updatedAt(LocalDateTime v) { this.updatedAt = v; return this; }

        public Task build() { return new Task(this); }
    }
}
