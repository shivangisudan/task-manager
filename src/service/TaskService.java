package service;

import event.TaskEvent;
import event.TaskEventListener;
import exception.ApiException;
import exception.BadGatewayException;
import exception.ConflictException;
import exception.NotFoundException;
import exception.ValidationException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import model.ParsedTask;
import model.Priority;
import model.Task;
import model.TaskRequest;
import parser.BreakdownStrategy;
import parser.TaskParser;
import repository.TaskRepository;
import service.IdempotencyStore.StoredRecord;

/**
 * Business logic. Depends on interfaces (TaskRepository, TaskParser,
 * BreakdownStrategy), not concrete classes (Dependency Inversion).
 * Also the Observer subject: listeners register here and get notified
 * after a task is created, updated, completed, or deleted.
 */
public class TaskService {

    private final TaskRepository repository;
    private final TaskParser taskParser;
    private final BreakdownStrategy breakdownStrategy;
    private final IdempotencyStore idempotencyStore;
    private final List<TaskEventListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicInteger idSequence = new AtomicInteger(1);

    public TaskService(TaskRepository repository, TaskParser taskParser, BreakdownStrategy breakdownStrategy) {
        this(repository, taskParser, breakdownStrategy, IdempotencyStore.getInstance());
    }

    public TaskService(TaskRepository repository, TaskParser taskParser,
                       BreakdownStrategy breakdownStrategy, IdempotencyStore idempotencyStore) {
        this.repository = repository;
        this.taskParser = taskParser;
        this.breakdownStrategy = breakdownStrategy;
        this.idempotencyStore = idempotencyStore;
    }

    // ---------- Observer ----------

    public void addListener(TaskEventListener listener) {
        listeners.add(listener);
    }

    public void removeListener(TaskEventListener listener) {
        listeners.remove(listener);
    }

    private void notify(TaskEvent.Type type, Task task) {
        TaskEvent event = new TaskEvent(type, task);
        for (TaskEventListener listener : listeners) {
            listener.onEvent(event);
        }
    }

    // ---------- CRUD ----------

    public Task create(TaskRequest request) {
        return create(request, null);
    }

    /**
     * Creates a task. With an idempotency key, retrying the same request
     * returns the stored response; reusing the key with a different
     * request is a 422. Only successful responses are stored.
     */
    public Task create(TaskRequest request, String idempotencyKey) {
        String fingerprint = "create|" + request.fingerprint();
        StoredRecord stored = idempotencyStore.lookup(idempotencyKey);
        if (stored != null) {
            if (stored.fingerprint().equals(fingerprint)) {
                return repository.findById((Integer) stored.body())
                        .orElseThrow(() -> new NotFoundException((Integer) stored.body()));
            }
            throw new ConflictException("Idempotency key already used with a different request: " + idempotencyKey);
        }

        Task task = buildTask(idSequence.getAndIncrement(), request, null);
        repository.save(task);
        if (idempotencyKey != null) {
            idempotencyStore.store(idempotencyKey, fingerprint, 201, task.getId());
        }
        notify(TaskEvent.Type.CREATED, task);
        return task;
    }

    public Task get(int id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException(id));
    }

    public Task update(int id, TaskRequest request) {
        Task existing = get(id);

        String newTitle = existing.getTitle();
        String newDescription = existing.getDescription();
        boolean newCompleted = existing.isCompleted();

        List<ApiException.FieldIssue> issues = new ArrayList<>();
        if (request.getTitle() != null) {
            if (request.getTitle().isBlank()) issues.add(new ApiException.FieldIssue("title", "must not be empty"));
            else newTitle = request.getTitle().trim();
        }
        if (request.getDescription() != null) {
            if (request.getDescription().isBlank()) issues.add(new ApiException.FieldIssue("description", "must not be empty"));
            else newDescription = request.getDescription().trim();
        }
        if (request.getCompleted() != null) {
            Boolean parsed = parseCompleted(request.getCompleted());
            if (parsed == null) issues.add(new ApiException.FieldIssue("completed", "must be \"true\" or \"false\""));
            else newCompleted = parsed;
        }
        LocalDate newDueDate = existing.getDueDate();
        if (request.getDueDate() != null) {
            try {
                newDueDate = parseDate(request.getDueDate());
            } catch (ValidationException e) {
                issues.addAll(e.getDetails());
            }
        }
        Priority newPriority = existing.getPriority();
        if (request.getPriority() != null && !request.getPriority().isBlank()) {
            Priority p = Priority.parse(request.getPriority());
            if (p == null) issues.add(new ApiException.FieldIssue("priority", "must be LOW, MEDIUM or HIGH"));
            else newPriority = p;
        }
        String newRecurrence = existing.getRecurrence();
        if (request.getRecurrence() != null) {
            newRecurrence = request.getRecurrence().isBlank() ? null : request.getRecurrence().trim();
        }
        if (!issues.isEmpty()) {
            throw new ValidationException(issues);
        }

        Task updated = new Task.Builder(existing.getId(), newTitle, newDescription, newCompleted)
                .dueDate(newDueDate).priority(newPriority).parentId(existing.getParentId())
                .recurrence(newRecurrence).createdAt(existing.getCreatedAt())
                .updatedAt(java.time.LocalDateTime.now())
                .build();
        repository.save(updated);
        notify(TaskEvent.Type.UPDATED, updated);
        return updated;
    }

    public Task complete(int id) {
        Task existing = get(id);
        Task completed = existing.markCompleted();
        repository.save(completed);
        notify(TaskEvent.Type.COMPLETED, completed);
        return completed;
    }

    /** Deletes a task. Deleting a parent also deletes its subtasks. */
    public void delete(int id) {
        Task existing = get(id);
        for (Task sub : subtasksOf(id)) {
            repository.delete(sub.getId());
            notify(TaskEvent.Type.DELETED, sub);
        }
        repository.delete(existing.getId());
        notify(TaskEvent.Type.DELETED, existing);
    }

    // ---------- AI-native creation ----------

    /**
     * Turns plain English into a structured task via the parser, then runs
     * it through the same validation as any other request. If the model's
     * output fails validation, nothing is saved and a 502 is thrown
     * (the "never trust the model" rule). Idempotent via the optional key.
     */
    public Task createFromText(String text, String idempotencyKey) {
        if (text == null || text.isBlank()) {
            throw new ValidationException("text", "must not be empty");
        }
        String fingerprint = "createFromText|" + text;
        StoredRecord stored = idempotencyStore.lookup(idempotencyKey);
        if (stored != null) {
            if (stored.fingerprint().equals(fingerprint)) {
                return repository.findById((Integer) stored.body())
                        .orElseThrow(() -> new NotFoundException((Integer) stored.body()));
            }
            throw new ConflictException("Idempotency key already used with a different request: " + idempotencyKey);
        }

        ParsedTask parsed = taskParser.parse(text, LocalDate.now().toString());
        TaskRequest request = parsed.toTaskRequest();
        try {
            validate(request);
        } catch (ValidationException e) {
            throw new BadGatewayException("LLM output failed validation: " + e.getDetails());
        }

        Task task = buildTask(idSequence.getAndIncrement(), request, null);
        repository.save(task);
        if (idempotencyKey != null) {
            idempotencyStore.store(idempotencyKey, fingerprint, 201, task.getId());
        }
        notify(TaskEvent.Type.CREATED, task);
        return task;
    }

    // ---------- Subtasks and breakdown ----------

    /** Creates a subtask under an existing parent. A subtask cannot have subtasks. */
    public Task createSubtask(int parentId, TaskRequest request) {
        Task parent = get(parentId);
        if (parent.isSubtask()) {
            throw new ValidationException("parentId", "a subtask cannot have subtasks");
        }
        Task child = buildTask(idSequence.getAndIncrement(), request, parentId);
        repository.save(child);
        notify(TaskEvent.Type.CREATED, child);
        return child;
    }

    public List<Task> subtasksOf(int parentId) {
        get(parentId);
        List<Task> out = new ArrayList<>();
        for (Task t : repository.findAll()) {
            if (t.getParentId() != null && t.getParentId() == parentId) out.add(t);
        }
        return out;
    }

    /**
     * Breaks a task into subtasks via the BreakdownStrategy. Every item the
     * model returns is validated first; if any item is invalid, or the call
     * fails, nothing is saved. A subtask cannot be broken down. Idempotent
     * via the optional key.
     */
    @SuppressWarnings("unchecked")
    public List<Task> breakDown(int id, String idempotencyKey) {
        Task parent = get(id);
        if (parent.isSubtask()) {
            throw new ValidationException("id", "a subtask cannot be broken down");
        }

        String fingerprint = "breakDown|" + id;
        StoredRecord stored = idempotencyStore.lookup(idempotencyKey);
        if (stored != null) {
            if (stored.fingerprint().equals(fingerprint)) {
                List<Task> out = new ArrayList<>();
                for (Integer subId : (List<Integer>) stored.body()) {
                    out.add(get(subId));
                }
                return out;
            }
            throw new ConflictException("Idempotency key already used with a different request: " + idempotencyKey);
        }

        List<TaskRequest> subRequests = breakdownStrategy.breakDown(parent.getTitle(), parent.getDescription());
        List<TaskRequest> validated = new ArrayList<>();
        for (TaskRequest req : subRequests) {
            try {
                validate(req);
            } catch (ValidationException e) {
                throw new BadGatewayException("LLM output failed validation: " + e.getDetails());
            }
            validated.add(req);
        }

        List<Task> subtasks = new ArrayList<>();
        for (TaskRequest req : validated) {
            Task child = buildTask(idSequence.getAndIncrement(), req, id);
            repository.save(child);
            subtasks.add(child);
            notify(TaskEvent.Type.CREATED, child);
        }
        if (idempotencyKey != null) {
            idempotencyStore.store(idempotencyKey, fingerprint, 201,
                    subtasks.stream().map(Task::getId).toList());
        }
        return subtasks;
    }

    // ---------- Filtering, search, sorting, pagination ----------

    /** Runs filters, search, sort and pagination together in one call. */
    public Map<String, Object> list(TaskQuery query) {
        List<TaskFilter> filters = new ArrayList<>();
        if (query.getCompleted() != null) {
            Boolean want = parseCompleted(query.getCompleted());
            if (want == null) {
                throw new ValidationException("completed", "must be \"true\" or \"false\"");
            }
            filters.add(new Filters.CompletedFilter(want));
        }
        if (query.getPriority() != null && !query.getPriority().isBlank()) {
            Priority want = Priority.parse(query.getPriority());
            if (want == null) {
                throw new ValidationException("priority", "must be LOW, MEDIUM or HIGH");
            }
            filters.add(new Filters.PriorityFilter(want));
        }
        if (query.getDueBefore() != null && !query.getDueBefore().isBlank()) {
            filters.add(new Filters.DueBeforeFilter(parseDate(query.getDueBefore())));
        }
        if (query.getSearch() != null && !query.getSearch().isBlank()) {
            filters.add(new Filters.SearchFilter(query.getSearch().trim()));
        }

        List<Task> tasks = new ArrayList<>();
        for (Task t : repository.findAll()) {
            boolean keep = true;
            for (TaskFilter filter : filters) {
                if (!filter.test(t)) { keep = false; break; }
            }
            if (keep) tasks.add(t);
        }

        SortStrategy sort = switch (query.getSortBy() == null ? "createdAt" : query.getSortBy()) {
            case "createdAt" -> new Sorts.CreatedAtSort();
            case "dueDate" -> new Sorts.DueDateSort();
            case "priority" -> new Sorts.PrioritySort();
            case "title" -> new Sorts.TitleSort();
            default -> throw new ValidationException("sortBy", "must be createdAt, dueDate, priority or title");
        };
        Comparator<Task> comparator = sort.comparator();
        if ("desc".equalsIgnoreCase(query.getOrder() == null ? "asc" : query.getOrder())) {
            comparator = comparator.reversed();
        } else if (query.getOrder() != null && !"asc".equalsIgnoreCase(query.getOrder())) {
            throw new ValidationException("order", "must be \"asc\" or \"desc\"");
        }
        tasks.sort(comparator);

        int total = tasks.size();
        int p = query.getPage() == null ? 0 : query.getPage();
        int s = query.getSize() == null ? 20 : query.getSize();
        if (p < 0) throw new ValidationException("page", "must be >= 0");
        if (s < 1) throw new ValidationException("size", "must be >= 1");
        int from = Math.min(p * s, total);
        int to = Math.min(from + s, total);
        List<Task> items = tasks.subList(from, to);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items.stream().map(TaskService::toMap).toList());
        result.put("page", p);
        result.put("size", s);
        result.put("total", total);
        return result;
    }

    // ---------- helpers ----------

    private Task buildTask(int id, TaskRequest request, Integer parentId) {
        validate(request);
        Task.Builder b = new Task.Builder(id, request.getTitle().trim(),
                request.getDescription().trim(), parseCompleted(request.getCompleted()));
        if (request.getDueDate() != null && !request.getDueDate().isBlank()) {
            b.dueDate(parseDate(request.getDueDate()));
        }
        if (request.getPriority() != null && !request.getPriority().isBlank()) {
            b.priority(Priority.parse(request.getPriority()));
        }
        if (parentId != null) b.parentId(parentId);
        if (request.getRecurrence() != null && !request.getRecurrence().isBlank()) {
            b.recurrence(request.getRecurrence().trim());
        }
        return b.build();
    }

    /** All create-time rules, collected so one request can report several problems. */
    private static void validate(TaskRequest request) {
        List<ApiException.FieldIssue> issues = new ArrayList<>();
        if (request.getTitle() == null || request.getTitle().isBlank()) {
            issues.add(new ApiException.FieldIssue("title", "must not be empty"));
        }
        if (request.getDescription() == null || request.getDescription().isBlank()) {
            issues.add(new ApiException.FieldIssue("description", "must not be empty"));
        }
        if (request.getCompleted() == null || parseCompleted(request.getCompleted()) == null) {
            issues.add(new ApiException.FieldIssue("completed", "must be exactly \"true\" or \"false\""));
        }
        if (request.getDueDate() != null && !request.getDueDate().isBlank()) {
            try {
                parseDate(request.getDueDate());
            } catch (ValidationException e) {
                issues.addAll(e.getDetails());
            }
        }
        if (request.getPriority() != null && !request.getPriority().isBlank()
                && Priority.parse(request.getPriority()) == null) {
            issues.add(new ApiException.FieldIssue("priority", "must be LOW, MEDIUM or HIGH"));
        }
        if (!issues.isEmpty()) {
            throw new ValidationException(issues);
        }
    }

    private static LocalDate parseDate(String raw) {
        if (raw == null) {
            throw new ValidationException("dueDate", "must be a real date in YYYY-MM-DD format");
        }
        try {
            // LocalDate.parse is strict: 2026-02-30 is rejected.
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new ValidationException("dueDate", "must be a real date in YYYY-MM-DD format: " + raw);
        }
    }

    private static Boolean parseCompleted(String raw) {
        if (raw == null) return null;
        if (raw.trim().equals("true")) return Boolean.TRUE;
        if (raw.trim().equals("false")) return Boolean.FALSE;
        return null;
    }

    /** JSON-style view of a task. */
    public static Map<String, Object> toMap(Task t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("title", t.getTitle());
        m.put("description", t.getDescription());
        m.put("completed", t.isCompleted());
        m.put("dueDate", t.getDueDate() == null ? null : t.getDueDate().toString());
        m.put("priority", t.getPriority().name());
        m.put("parentId", t.getParentId());
        m.put("recurrence", t.getRecurrence());
        m.put("createdAt", t.getCreatedAt().toString());
        m.put("updatedAt", t.getUpdatedAt().toString());
        return m;
    }
}
