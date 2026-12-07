package repository;

import java.util.List;
import java.util.Optional;
import model.Task;

/** Storage contract. The service depends on this interface, not on a concrete store. */
public interface TaskRepository {
    Task save(Task task);
    Optional<Task> findById(int id);
    List<Task> findAll();
    boolean delete(int id);
}
