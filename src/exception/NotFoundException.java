package exception;

/** 404 NOT_FOUND: no task with the requested id. */
public class NotFoundException extends ApiException {
    public NotFoundException(int id) { super(404, "NOT_FOUND", "Task not found: " + id); }
}
