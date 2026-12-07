package repository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import model.Task;

/** Singleton in-memory store, synchronized so it is safe under threads. */
public final class InMemoryTaskRepository implements TaskRepository {

    private static final InMemoryTaskRepository INSTANCE = new InMemoryTaskRepository();

    private final Map<Integer, Task> tasks = new LinkedHashMap<>();

    private InMemoryTaskRepository() {}

    public static InMemoryTaskRepository getInstance() {
        return INSTANCE;
    }

    @Override
    public synchronized Task save(Task task) {
        tasks.put(task.getId(), task);
        return task;
    }

    @Override
    public synchronized Optional<Task> findById(int id) {
        return Optional.ofNullable(tasks.get(id));
    }

    @Override
    public synchronized List<Task> findAll() {
        return new ArrayList<>(tasks.values());
    }

    @Override
    public synchronized boolean delete(int id) {
        return tasks.remove(id) != null;
    }

    /** Test/demo hook: clears the store. */
    public synchronized void clear() {
        tasks.clear();
    }
}
