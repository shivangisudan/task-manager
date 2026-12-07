package api;

import exception.ApiException;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import model.Task;
import model.TaskRequest;
import service.TaskQuery;
import service.IdempotencyStore;
import service.TaskService;

/**
 * Public operations. Each wraps its work in try/catch: ApiException becomes
 * the standard error shape (via ErrorResponseFactory), any other exception
 * becomes a 500 in the same shape. No exception escapes.
 */
public class TaskApi {

    private final TaskService service;

    public TaskApi(TaskService service) {
        this.service = service;
    }

    /** The service, for listener registration in Main/tests. */
    public TaskService getService() { return service; }

    public ApiResponse createTask(TaskRequest request) {
        return createTask(request, null);
    }

    public ApiResponse createTask(TaskRequest request, String idempotencyKey) {
        return call(() -> {
            boolean replay = idempotencyKey != null
                    && IdempotencyStoreHolder.isReplay(idempotencyKey, "create|" + request.fingerprint());
            Task task = service.create(request, idempotencyKey);
            return new ApiResponse(replay ? 200 : 201, TaskService.toMap(task));
        });
    }

    public ApiResponse getTask(int id) {
        return call(() -> ApiResponse.ok(TaskService.toMap(service.get(id))));
    }

    public ApiResponse updateTask(int id, TaskRequest request) {
        return call(() -> ApiResponse.ok(TaskService.toMap(service.update(id, request))));
    }

    public ApiResponse completeTask(int id) {
        return call(() -> ApiResponse.ok(TaskService.toMap(service.complete(id))));
    }

    public ApiResponse deleteTask(int id) {
        return call(() -> {
            service.delete(id);
            return ApiResponse.ok(Map.of("deleted", true));
        });
    }

    /** Plain English -> structured task, via the parser. Idempotent via the key. */
    public ApiResponse createTaskFromText(String text, String idempotencyKey) {
        return call(() -> {
            boolean replay = idempotencyKey != null
                    && IdempotencyStoreHolder.isReplay(idempotencyKey, "createFromText|" + text);
            Task task = service.createFromText(text, idempotencyKey);
            return new ApiResponse(replay ? 200 : 201, TaskService.toMap(task));
        });
    }

    public ApiResponse createSubtask(int parentId, TaskRequest request) {
        return call(() -> new ApiResponse(201, TaskService.toMap(service.createSubtask(parentId, request))));
    }

    public ApiResponse listSubtasks(int parentId) {
        return call(() -> ApiResponse.ok(
                service.subtasksOf(parentId).stream().map(TaskService::toMap).toList()));
    }

    /** Breaks a task into subtasks via the BreakdownStrategy. Idempotent via the key. */
    public ApiResponse breakDownTask(int id, String idempotencyKey) {
        return call(() -> {
            boolean replay = idempotencyKey != null
                    && IdempotencyStoreHolder.isReplay(idempotencyKey, "breakDown|" + id);
            List<Task> subtasks = service.breakDown(id, idempotencyKey);
            return new ApiResponse(replay ? 200 : 201, Map.of(
                    "parentId", id,
                    "subtasks", subtasks.stream().map(TaskService::toMap).toList()));
        });
    }

    /** Filtering, search, sorting and pagination in one call. */
    public ApiResponse listTasks(TaskQuery query) {
        return call(() -> ApiResponse.ok(service.list(query)));
    }

    private ApiResponse call(Supplier<ApiResponse> op) {
        try {
            return op.get();
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return ErrorResponseFactory.fromUnexpected(e);
        }
    }

    /** Checks the shared store so a replay is reported with 200 instead of 201. */
    private static final class IdempotencyStoreHolder {
        static boolean isReplay(String key, String fingerprint) {
            IdempotencyStore.StoredRecord r = IdempotencyStore.getInstance().lookup(key);
            return r != null && r.fingerprint().equals(fingerprint);
        }
    }
}
