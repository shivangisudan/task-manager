package service;

import model.Task;

/** One filter. Adding a new filter means adding a class, not editing existing ones. */
public interface TaskFilter {
    boolean test(Task task);
}
