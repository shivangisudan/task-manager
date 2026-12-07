package service;

import java.util.Comparator;
import model.Task;

/** The built-in sort orders, one class each (Open/Closed). */
public final class Sorts {

    private Sorts() {}

    public static final class CreatedAtSort implements SortStrategy {
        @Override public Comparator<Task> comparator() { return Comparator.comparing(Task::getCreatedAt); }
    }

    public static final class DueDateSort implements SortStrategy {
        @Override public Comparator<Task> comparator() {
            return Comparator.comparing(Task::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()));
        }
    }

    public static final class PrioritySort implements SortStrategy {
        @Override public Comparator<Task> comparator() { return Comparator.comparing(Task::getPriority); }
    }

    public static final class TitleSort implements SortStrategy {
        @Override public Comparator<Task> comparator() {
            return Comparator.comparing(Task::getTitle, String.CASE_INSENSITIVE_ORDER);
        }
    }
}
