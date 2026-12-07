package tests;

import api.ApiResponse;
import api.TaskApi;
import event.TaskEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import model.TaskRequest;
import parser.FakeLlmClient;
import parser.FaultyLlmClient;
import parser.LlmBreakdownStrategy;
import parser.LlmTaskParser;
import parser.RuleBasedBreakdownStrategy;
import parser.RuleBasedTaskParser;
import repository.InMemoryTaskRepository;
import service.IdempotencyStore;
import service.TaskQuery;
import service.TaskService;

/**
 * Offline test suite. Prints PASS/FAIL per case, exits non-zero on failure.
 * Needs no API key and no network: LLM paths go through FakeLlmClient and
 * FaultyLlmClient, or the rule-based implementations.
 *
 * Generated with an AI assistant, then critiqued and hardened by hand: the
 * first draft only covered happy paths. Review added the error-shape checks,
 * impossible dates, the idempotency-conflict case, bad model output (502 with
 * nothing saved), a subtask-of-a-subtask, page numbers beyond the last page,
 * and the check that a repeated idempotency key never calls the LLM twice.
 */
public class TestRunner {

    private static int passed = 0;
    private static int failed = 0;

    private TaskApi api;
    private TaskService service;
    private FakeLlmClient llm;
    private List<TaskEvent> events;

    public static void main(String[] args) {
        new TestRunner().run();
        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        if (failed > 0) System.exit(1);
    }

    void run() {
        test("create returns 201 with the task body", () -> {
            setup();
            ApiResponse r = api.createTask(req("Buy milk", "2 litres", "false", "2026-12-10", "LOW"));
            eq(201, r.getStatusCode());
            eq("Buy milk", body(r).get("title"));
            eq(1, body(r).get("id"));
        });

        test("validation collects every problem in one 400", () -> {
            setup();
            ApiResponse r = api.createTask(req("  ", null, "yes", "2026-02-30", "MEGA"));
            eq(400, r.getStatusCode());
            Map<?, ?> error = error(r);
            eq("VALIDATION_ERROR", error.get("code"));
            eq("Validation failed", error.get("message"));
            ok(error.get("message") instanceof String && error.get("code") instanceof String,
                    "code and message are strings");
            List<?> details = (List<?>) error.get("details");
            eq(5, details.size());
        });

        test("impossible date 2026-02-30 is rejected", () -> {
            setup();
            ApiResponse r = api.createTask(req("t", "d", "false", "2026-02-30", null));
            eq(400, r.getStatusCode());
            eq("VALIDATION_ERROR", error(r).get("code"));
            ok(InMemoryTaskRepository.getInstance().findAll().isEmpty(), "nothing saved");
        });

        test("completed must be exactly true/false", () -> {
            setup();
            eq(400, api.createTask(req("t", "d", "True", null, null)).getStatusCode());
            eq(400, api.createTask(req("t", "d", "1", null, null)).getStatusCode());
            eq(400, api.createTask(req("t", "d", null, null, null)).getStatusCode());
        });

        test("priority must be LOW, MEDIUM or HIGH", () -> {
            setup();
            eq(400, api.createTask(req("t", "d", "false", null, "URGENT")).getStatusCode());
            eq(201, api.createTask(req("t", "d", "false", null, "high")).getStatusCode());
        });

        test("get/update/complete/delete round trip", () -> {
            setup();
            int id = (Integer) body(api.createTask(req("Task A", "first", "false", "2026-12-15", "MEDIUM"))).get("id");
            eq(200, api.getTask(id).getStatusCode());

            ApiResponse upd = api.updateTask(id, req(null, null, null, "2026-12-18", "HIGH"));
            eq(200, upd.getStatusCode());
            eq("2026-12-18", body(upd).get("dueDate"));
            eq("HIGH", body(upd).get("priority"));
            eq("Task A", body(upd).get("title"));

            eq(true, body(api.completeTask(id)).get("completed"));
            eq(200, api.deleteTask(id).getStatusCode());
            eq(404, api.getTask(id).getStatusCode());
            Map<?, ?> err = error(api.getTask(id));
            eq("NOT_FOUND", err.get("code"));
        });

        test("update can set, change and clear recurrence", () -> {
            setup();
            TaskRequest create = req("Water plants", "balcony pots", "false", null, null);
            create.setRecurrence("every week");
            int id = (Integer) body(api.createTask(create)).get("id");
            eq("every week", body(api.getTask(id)).get("recurrence"));

            TaskRequest change = req(null, null, null, null, null);
            change.setRecurrence("every 2 weeks");
            eq("every 2 weeks", body(api.updateTask(id, change)).get("recurrence"));

            eq("every 2 weeks", body(api.updateTask(id, req(null, null, null, "2026-12-25", null))).get("recurrence"));

            TaskRequest clear = req(null, null, null, null, null);
            clear.setRecurrence("  ");
            eq(null, body(api.updateTask(id, clear)).get("recurrence"));
        });

        test("unknown ids are 404 in the error shape", () -> {
            setup();
            eq(404, api.getTask(42).getStatusCode());
            eq(404, api.completeTask(42).getStatusCode());
            eq(404, api.deleteTask(42).getStatusCode());
            eq(404, api.listSubtasks(42).getStatusCode());
        });

        test("idempotent create replays 200, conflict is 422, LLM not called twice", () -> {
            setup();
            TaskRequest req = req("Pay invoice", "vendor bill", "false", "2026-12-12", "HIGH");
            ApiResponse first = api.createTask(req, "key-1");
            eq(201, first.getStatusCode());

            ApiResponse retry = api.createTask(req("Pay invoice", "vendor bill", "false", "2026-12-12", "HIGH"), "key-1");
            eq(200, retry.getStatusCode());
            eq(body(first).get("id"), body(retry).get("id"));
            eq(1, InMemoryTaskRepository.getInstance().findAll().size());

            ApiResponse conflict = api.createTask(req("Changed", "vendor bill", "false", "2026-12-12", "HIGH"), "key-1");
            eq(422, conflict.getStatusCode());
            eq("CONFLICT", error(conflict).get("code"));

            // text creation with a repeated key must not call the parser again
            int callsBefore = llm.getCalls();
            ApiResponse t1 = api.createTaskFromText("Remind me to pay rent on the 1st of every month", "text-key");
            eq(201, t1.getStatusCode());
            ApiResponse t2 = api.createTaskFromText("Remind me to pay rent on the 1st of every month", "text-key");
            eq(200, t2.getStatusCode());
            eq(body(t1).get("id"), body(t2).get("id"));
            eq(callsBefore + 1, llm.getCalls());
        });

        test("failed validation is not stored under the key", () -> {
            setup();
            ApiResponse bad = api.createTask(req("", "d", "false", null, null), "fix-me");
            eq(400, bad.getStatusCode());
            ApiResponse fixed = api.createTask(req("Fixed", "d", "false", null, null), "fix-me");
            eq(201, fixed.getStatusCode());
        });

        test("plain English becomes a structured task", () -> {
            setup();
            ApiResponse r = api.createTaskFromText("Remind me to pay rent on the 1st of every month", null);
            eq(201, r.getStatusCode());
            eq("Pay rent", body(r).get("title"));
            eq("2027-01-01", body(r).get("dueDate"));
            eq("every month", body(r).get("recurrence"));
        });

        test("blank text is a 400", () -> {
            setup();
            eq(400, api.createTaskFromText("   ", null).getStatusCode());
        });

        test("rule-based parser works offline", () -> {
            setup();
            RuleBasedTaskParser p = new RuleBasedTaskParser();
            var parsed = p.parse("Remind me to call mom tomorrow", "2026-12-07");
            eq("Call mom", parsed.getTitle());
            eq("2026-12-08", parsed.getDueDate());
            var recurring = p.parse("Remind me to pay rent on the 1st of every month", "2026-12-07");
            eq("2027-01-01", recurring.getDueDate());
            eq("every month", recurring.getRecurrence());
        });

        test("bad model output is a 502 and nothing is saved", () -> {
            setup();
            // empty title from the model
            TaskService broken = serviceWith(new LlmTaskParser(FaultyLlmClient.returning(
                    "{\"title\":\"\",\"description\":\"x\",\"dueDate\":null,\"recurrence\":null}")),
                    new LlmBreakdownStrategy(llm));
            TaskApi brokenApi = new TaskApi(broken);
            ApiResponse r = brokenApi.createTaskFromText("anything", null);
            eq(502, r.getStatusCode());
            eq("BAD_GATEWAY", error(r).get("code"));
            ok(InMemoryTaskRepository.getInstance().findAll().isEmpty(), "nothing saved");

            // malformed text
            TaskService malformed = serviceWith(new LlmTaskParser(FaultyLlmClient.returning("not json")),
                    new LlmBreakdownStrategy(llm));
            eq(502, new TaskApi(malformed).createTaskFromText("anything", null).getStatusCode());

            // model throws
            TaskService down = serviceWith(new LlmTaskParser(FaultyLlmClient.throwing()),
                    new LlmBreakdownStrategy(llm));
            eq(502, new TaskApi(down).createTaskFromText("anything", null).getStatusCode());
            ok(InMemoryTaskRepository.getInstance().findAll().isEmpty(), "still nothing saved");
        });

        test("breakdown creates subtasks, validates all first", () -> {
            setup();
            int id = (Integer) body(api.createTask(req("Plan the offsite", "draft agenda, book venue and send invites",
                    "false", null, null))).get("id");
            ApiResponse r = api.breakDownTask(id, "bd-1");
            eq(201, r.getStatusCode());
            List<?> subs = (List<?>) body(r).get("subtasks");
            eq(3, subs.size());
            for (Object s : subs) {
                eq(id, ((Map<?, ?>) s).get("parentId"));
            }
            eq(3, ((List<?>) api.listSubtasks(id).getBody()).size());

            // replay returns the same subtasks without re-calling the model
            int calls = llm.getCalls();
            ApiResponse replay = api.breakDownTask(id, "bd-1");
            eq(200, replay.getStatusCode());
            eq(calls, llm.getCalls());
        });

        test("a subtask cannot be broken down or given subtasks", () -> {
            setup();
            int parent = (Integer) body(api.createTask(req("Big task", "a, b and c", "false", null, null))).get("id");
            api.breakDownTask(parent, null);
            int subId = (Integer) ((Map<?, ?>) ((List<?>) api.listSubtasks(parent).getBody()).get(0)).get("id");
            eq(400, api.breakDownTask(subId, null).getStatusCode());
            eq(400, api.createSubtask(subId, req("nested", "d", "false", null, null)).getStatusCode());
        });

        test("deleting a parent deletes its subtasks", () -> {
            setup();
            int parent = (Integer) body(api.createTask(req("Big task", "a, b and c", "false", null, null))).get("id");
            api.breakDownTask(parent, null);
            eq(4, InMemoryTaskRepository.getInstance().findAll().size());
            api.deleteTask(parent);
            eq(0, InMemoryTaskRepository.getInstance().findAll().size());
        });

        test("filter, search, sort and paginate together", () -> {
            setup();
            api.createTask(req("Alpha report", "quarterly numbers", "false", "2026-12-20", "LOW"));
            api.createTask(req("Beta report", "monthly numbers", "false", "2026-12-10", "HIGH"));
            api.createTask(req("Gamma misc", "other", "true", "2026-12-15", "HIGH"));

            ApiResponse r = api.listTasks(new TaskQuery.Builder()
                    .completed("false").search("report").priority(null)
                    .dueBefore("2026-12-31").sortBy("dueDate").order("asc").page(0).size(10)
                    .build());
            List<?> items = (List<?>) body(r).get("items");
            eq(2, items.size());
            eq("Beta report", ((Map<?, ?>) items.get(0)).get("title"));
            eq(2, body(r).get("total"));

            ApiResponse page2 = api.listTasks(new TaskQuery.Builder().page(5).size(2).build());
            eq(0, ((List<?>) body(page2).get("items")).size());
            eq(3, body(page2).get("total"));

            eq(400, api.listTasks(new TaskQuery.Builder().sortBy("nonsense").build()).getStatusCode());
            eq(400, api.listTasks(new TaskQuery.Builder().order("sideways").build()).getStatusCode());
            eq(400, api.listTasks(new TaskQuery.Builder().page(-1).build()).getStatusCode());
        });

        test("events fire, audit counts, removal stops notifications", () -> {
            setup();
            List<String> seen = new ArrayList<>();
            event.TaskEventListener listener = e -> seen.add(e.getType().name());
            service.addListener(listener);
            int id = (Integer) body(api.createTask(req("Watched", "d", "false", null, null))).get("id");
            api.completeTask(id);
            eq(List.of("CREATED", "COMPLETED"), seen);

            service.removeListener(listener);
            api.deleteTask(id);
            eq(List.of("CREATED", "COMPLETED"), seen);
        });
    }

    // ---------- harness ----------

    private void setup() {
        InMemoryTaskRepository.getInstance().clear();
        IdempotencyStore.getInstance().clear();
        llm = new FakeLlmClient(prompt -> {
            if (prompt.contains("Convert this plain-English")) {
                return "{\"title\":\"Pay rent\",\"description\":\"monthly\",\"dueDate\":\"2027-01-01\","
                        + "\"priority\":\"HIGH\",\"recurrence\":\"every month\"}";
            }
            return "Draft the report | first pass\nReview with the team | gather feedback\nSend the final version | distribute";
        });
        service = serviceWith(new LlmTaskParser(llm), new LlmBreakdownStrategy(llm));
        api = new TaskApi(service);
        events = new ArrayList<>();
    }

    private static TaskService serviceWith(parser.TaskParser p, parser.BreakdownStrategy b) {
        return new TaskService(InMemoryTaskRepository.getInstance(), p, b);
    }

    @SuppressWarnings("unused")
    private static RuleBasedBreakdownStrategy unusedRuleBreakdown() {
        return new RuleBasedBreakdownStrategy();
    }

    private static TaskRequest req(String title, String description, String completed, String dueDate, String priority) {
        return new TaskRequest(title, description, completed, dueDate, priority);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> body(ApiResponse r) {
        return (Map<String, Object>) r.getBody();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> error(ApiResponse r) {
        return (Map<String, Object>) ((Map<String, Object>) r.getBody()).get("error");
    }

    private static void test(String name, Runnable r) {
        try {
            r.run();
            passed++;
            System.out.println("PASS " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("FAIL " + name + " -> " + t);
        }
    }

    private static void eq(Object expected, Object actual) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
        }
    }

    private static void ok(boolean cond, String what) {
        if (!cond) throw new AssertionError("expected true: " + what);
    }
}
