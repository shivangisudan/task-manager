package app;

import api.ApiResponse;
import api.TaskApi;
import event.AuditTrailListener;
import event.ConsoleLogListener;
import model.TaskRequest;
import parser.ParserFactory;
import repository.InMemoryTaskRepository;
import service.TaskQuery;
import service.TaskService;

/**
 * Demo driver: exercises every TaskApi operation and prints each ApiResponse.
 * ParserFactory picks the LLM parser when LLM_API_KEY is set, otherwise the
 * rule-based offline parser, so this runs with no key and no network.
 */
public class Main {

    public static void main(String[] args) {
        System.out.println("Task Manager started");

        TaskService service = new TaskService(
                InMemoryTaskRepository.getInstance(),
                ParserFactory.defaultParser(),
                ParserFactory.defaultBreakdownStrategy());
        TaskApi api = new TaskApi(service);

        ConsoleLogListener console = new ConsoleLogListener();
        AuditTrailListener audit = new AuditTrailListener();
        service.addListener(console);
        service.addListener(audit);

        // --- Plain CRUD ---
        ApiResponse report = api.createTask(
                new TaskRequest("Finish quarterly report", "Draft, review and send to the team",
                        "false", "2026-12-20", "HIGH"), "req-report-1");
        System.out.println("createTask: " + report.toJson());
        int reportId = bodyId(report);

        ApiResponse rent = api.createTaskFromText("Remind me to pay rent on the 1st of every month", "req-rent-1");
        System.out.println("createTaskFromText: " + rent.toJson());
        int rentId = bodyId(rent);

        System.out.println("getTask: " + api.getTask(reportId).toJson());
        System.out.println("updateTask: " + api.updateTask(reportId,
                new TaskRequest(null, null, null, "2026-12-22", null)).toJson());
        System.out.println("completeTask: " + api.completeTask(rentId).toJson());

        // --- Idempotency proof: same key twice, repository holds one task ---
        System.out.println("createTask retry (same key): " + api.createTask(
                new TaskRequest("Finish quarterly report", "Draft, review and send to the team",
                        "false", "2026-12-20", "HIGH"), "req-report-1").toJson());
        System.out.println("repository after idempotent retry (" + InMemoryTaskRepository.getInstance().findAll().size()
                + " tasks, expected 2): " + InMemoryTaskRepository.getInstance().findAll());

        // --- Subtasks and breakdown ---
        System.out.println("createSubtask: " + api.createSubtask(reportId,
                new TaskRequest("Collect the numbers", "Pull last quarter's metrics", "false", null, null)).toJson());
        System.out.println("breakDownTask: " + api.breakDownTask(reportId, "req-breakdown-1").toJson());
        System.out.println("listSubtasks: " + api.listSubtasks(reportId).toJson());

        // --- Filtering, search, sorting, pagination in one call ---
        System.out.println("listTasks (open, search 'report', by dueDate): " + api.listTasks(
                new TaskQuery.Builder()
                        .completed("false").search("report")
                        .sortBy("dueDate").order("asc").page(0).size(10)
                        .build()).toJson());

        // --- Error shapes ---
        System.out.println("getTask (unknown): " + api.getTask(9999).toJson());
        System.out.println("createTask (invalid): " + api.createTask(
                new TaskRequest("", "", "yes", "2026-02-30", "MEGA")).toJson());

        // --- Cascade delete proof ---
        System.out.println("repository before delete: " + InMemoryTaskRepository.getInstance().findAll());
        System.out.println("deleteTask (parent): " + api.deleteTask(reportId).toJson());
        System.out.println("repository after delete: " + InMemoryTaskRepository.getInstance().findAll());

        // --- Removing a listener stops its notifications ---
        service.removeListener(console);
        System.out.println("console listener removed; the next create prints no EVENT line:");
        System.out.println("createTask after removeListener: " + api.createTask(
                new TaskRequest("Book dentist appointment", "Ask for a morning slot",
                        "false", null, null)).toJson());

        System.out.println("audit counts: " + audit.getCounts());
    }

    private static int bodyId(ApiResponse response) {
        if (response.getBody() instanceof java.util.Map<?, ?> m && m.get("id") instanceof Number n) {
            return n.intValue();
        }
        return -1;
    }
}
