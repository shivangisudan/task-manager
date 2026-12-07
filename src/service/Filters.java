package service;

import java.time.LocalDate;
import model.Priority;
import model.Task;

/** The built-in filters, one class each (Open/Closed). */
public final class Filters {

    private Filters() {}

    /** Keeps tasks with the wanted completed state. */
    public static final class CompletedFilter implements TaskFilter {
        private final boolean completed;
        public CompletedFilter(boolean completed) { this.completed = completed; }
        @Override public boolean test(Task t) { return t.isCompleted() == completed; }
    }

    /** Keeps tasks with the wanted priority. */
    public static final class PriorityFilter implements TaskFilter {
        private final Priority priority;
        public PriorityFilter(Priority priority) { this.priority = priority; }
        @Override public boolean test(Task t) { return t.getPriority() == priority; }
    }

    /** Keeps tasks due on or before the limit; tasks with no due date are kept out. */
    public static final class DueBeforeFilter implements TaskFilter {
        private final LocalDate limit;
        public DueBeforeFilter(LocalDate limit) { this.limit = limit; }
        @Override public boolean test(Task t) {
            return t.getDueDate() != null && !t.getDueDate().isAfter(limit);
        }
    }

    /** Case-insensitive substring search over title and description. */
    public static final class SearchFilter implements TaskFilter {
        private final String needle;
        public SearchFilter(String search) { this.needle = search.toLowerCase(); }
        @Override public boolean test(Task t) {
            return t.getTitle().toLowerCase().contains(needle)
                    || t.getDescription().toLowerCase().contains(needle);
        }
    }
}
