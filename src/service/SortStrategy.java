package service;

import java.util.Comparator;
import model.Task;

/** One sort order. Adding a new sort means adding a class, not editing existing ones. */
public interface SortStrategy {
    Comparator<Task> comparator();
}
