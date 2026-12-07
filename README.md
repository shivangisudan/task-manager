# Task Manager Service

A task manager written in plain Java 17, no frameworks and no external
libraries. It uses an LLM to turn plain English — "Remind me to pay rent on
the 1st of every month" — into structured tasks, and to break big tasks into
subtasks. It supports subtasks, safe retries (idempotency), validation with
one consistent error shape, filtering, search, sorting and pagination.

The service works like a REST API without a web framework: every operation is
a Java method that returns an `ApiResponse` holding a **status code**
(200, 201, 400, 404, 422, 502, 503) and a JSON-style **body**. You call these
methods from a `Main` class. If the course later adds Spring Boot, the same
service classes can sit behind real HTTP endpoints without changes.

## Setup

- JDK 17 or newer. No other dependencies.
- Optional: an LLM API key for the live text parsing and breakdown. Without a
  key, the rule-based offline implementations are used instead and everything
  still runs.

```bash
# compile
javac -encoding UTF-8 -d out $(find src -name '*.java')

# run the demo (exercises every operation and prints each ApiResponse)
java -cp out app.Main

# compile and run the offline test suite
javac -encoding UTF-8 -d out $(find src test -name '*.java')
java -cp out tests.TestRunner
```

### LLM configuration

The key is read with `System.getenv("LLM_API_KEY")`. Never commit a key;
`.env` is in `.gitignore`.

| Variable | Meaning | Default |
| --- | --- | --- |
| `LLM_API_KEY` | API key | none: rule-based offline parsers are used; forcing the LLM client without a key returns 503 |
| `LLM_PROVIDER` | `anthropic` or `gemini` | `anthropic` |
| `LLM_MODEL` | model id | provider default |

`ParserFactory` returns the LLM parser when a key is present and the
rule-based parser otherwise (Factory + Strategy: the service does not care
which parser it receives).

## Package structure

```
src/
  model/       Task (immutable, Builder), TaskRequest, ParsedTask, Priority
  repository/  TaskRepository (interface), InMemoryTaskRepository (Singleton)
  service/     TaskService (business logic, validation, Observer subject),
               IdempotencyStore (Singleton), TaskQuery (Builder),
               TaskFilter + Filters, SortStrategy + Sorts (Open/Closed)
  parser/      TaskParser, LlmTaskParser, RuleBasedTaskParser,
               BreakdownStrategy, LlmBreakdownStrategy, RuleBasedBreakdownStrategy,
               LlmClient, HttpLlmClient, FakeLlmClient, FaultyLlmClient,
               ParserFactory, SimpleJson (hand-rolled JSON reader)
  event/       TaskEvent, TaskEventListener, ConsoleLogListener, AuditTrailListener
  exception/   ApiException, ValidationException (400), NotFoundException (404),
               ConflictException (422), BadGatewayException (502),
               ServiceUnavailableException (503)
  api/         TaskApi, ApiResponse, ErrorResponseFactory
  app/         Main
test/
  tests/       TestRunner (19 offline tests)
```

## TaskApi operations

Every method returns `ApiResponse`. Failures come back in the standard error
shape; no exception escapes.

| Operation | Parameters | Success | Errors |
| --- | --- | --- | --- |
| `createTask` | `TaskRequest`, optional `idempotencyKey` | 201 (200 on replay) | 400, 422 |
| `getTask` | `id` | 200 | 404 |
| `updateTask` | `id`, `TaskRequest` (only provided fields change) | 200 | 400, 404 |
| `completeTask` | `id` | 200 | 404 |
| `deleteTask` | `id` (deletes subtasks too) | 200 | 404 |
| `createTaskFromText` | `text`, optional `idempotencyKey` | 201 (200 on replay) | 400, 422, 502, 503 |
| `createSubtask` | `parentId`, `TaskRequest` | 201 | 400 (parent is a subtask), 404 |
| `listSubtasks` | `parentId` | 200 | 404 |
| `breakDownTask` | `id`, optional `idempotencyKey` | 201 (200 on replay) | 400 (subtask), 404, 422, 502, 503 |
| `listTasks` | `TaskQuery` (filters, search, sort, page) | 200 | 400 |

`TaskRequest` carries raw strings — `title`, `description`, `completed`,
`dueDate`, `priority` — so validation decides what is acceptable. Create
rules: `title` and `description` non-blank, `completed` exactly `"true"` or
`"false"`, `dueDate` a real `YYYY-MM-DD` date (`2026-02-30` is rejected),
`priority` one of `LOW`, `MEDIUM`, `HIGH`.

### Example calls and printed responses

Create:

```java
api.createTask(new TaskRequest("Finish quarterly report",
        "Draft, review and send to the team", "false", "2026-12-20", "HIGH"), "req-report-1");
```
```json
{"status":201,"body":{"id":1,"title":"Finish quarterly report","description":"Draft, review and send to the team","completed":false,"dueDate":"2026-12-20","priority":"HIGH","parentId":null,"recurrence":null,"createdAt":"2026-12-07T12:23:22","updatedAt":"2026-12-07T12:23:22"}}
```

Retrying the same create with the same key returns the stored response with
200 and creates nothing — the repository still holds one task.

Plain-English creation (LLM, or the rule-based parser offline):

```java
api.createTaskFromText("Remind me to pay rent on the 1st of every month", "req-rent-1");
```
```json
{"status":201,"body":{"id":2,"title":"Pay rent","description":"Remind me to pay rent on the 1st of every month","completed":false,"dueDate":"2027-01-01","priority":"MEDIUM","parentId":null,"recurrence":"every month", ...}}
```

Breakdown:

```java
api.breakDownTask(1, "req-breakdown-1");
```
```json
{"status":201,"body":{"parentId":1,"subtasks":[{"id":4,"title":"Draft the report","description":"first pass","parentId":1, ...}, ...]}}
```

Filtering, search, sorting and pagination together:

```java
api.listTasks(new TaskQuery.Builder()
        .completed("false").search("report")
        .sortBy("dueDate").order("asc").page(0).size(10).build());
```
```json
{"status":200,"body":{"items":[ ... ],"page":0,"size":10,"total":1}}
```

A validation error collects every problem at once, in the one error shape:

```java
api.createTask(new TaskRequest("", "", "yes", "2026-02-30", "MEGA"));
```
```json
{"status":400,"body":{"error":{"code":"VALIDATION_ERROR","message":"Validation failed","details":[{"field":"title","issue":"must not be empty"},{"field":"description","issue":"must not be empty"},{"field":"completed","issue":"must be exactly \"true\" or \"false\""},{"field":"dueDate","issue":"must be a real date in YYYY-MM-DD format: 2026-02-30"},{"field":"priority","issue":"must be LOW, MEDIUM or HIGH"}]}}}
```

## The TaskParser interface (plug in your own)

```java
public interface TaskParser {
    ParsedTask parse(String text, String today);
}
```

Implement it and hand it to `TaskService` (directly or via `ParserFactory`)
to change how plain English becomes a task. The same goes for
`BreakdownStrategy` (`List<TaskRequest> breakDown(String title, String description)`).
The service depends on the interfaces, not on any concrete parser.

## The prompts

Task creation (`LlmTaskParser.buildPrompt`):

> Convert this plain-English request into one structured task. Reply with
> ONLY a JSON object, no markdown fences, with keys: "title" (short string,
> required), "description" (string, may be empty), "dueDate" (ISO date
> yyyy-MM-dd or null), "priority" ("LOW", "MEDIUM" or "HIGH"), "recurrence"
> (short string like "every month" or null). Today is {today}. Request: {text}

Breakdown (`LlmBreakdownStrategy.buildPrompt`):

> Break this task into 3 to 7 concrete subtasks. Reply with ONLY plain text,
> one subtask per line, exactly in this format: Subtask title | short
> description. No numbering, no bullets, no extra commentary. Task: {title}
> Details: {description}

Why they are written this way: the creation prompt demands JSON with explicit
keys so the reply can be checked field by field with `SimpleJson` — "ONLY a
JSON object, no markdown fences" avoids having to parse prose around the data,
and including today's date lets the model resolve relative dates like "next
Friday". The breakdown prompt asks for `title | description` per line instead
of JSON because a line format is parsed with plain String methods and a
malformed line is easy to reject. Both prompts fix the output shape so the
"never trust the model" validation can reject anything off-spec.

## Design patterns

- **Builder** — `Task.Builder` (the only way to create a Task) and
  `TaskQuery.Builder` (all query fields optional).
- **Singleton** — `InMemoryTaskRepository` and `IdempotencyStore`.
- **Factory** — `ParserFactory` (LLM vs rule-based parser/strategy) and
  `ErrorResponseFactory` (the error shape is built in one place).
- **Strategy** — `TaskParser`, `BreakdownStrategy`, `LlmClient`,
  `TaskFilter`, `SortStrategy`: swappable behaviour behind interfaces.
- **Observer** — `TaskService` is the subject with `addListener` /
  `removeListener`; `ConsoleLogListener` and `AuditTrailListener` subscribe.
  `Main` shows that removing a listener stops its notifications.

## Testing

`tests.TestRunner` runs 19 offline tests and prints PASS/FAIL; it exits
non-zero on failure. No key or network needed: LLM paths use `FakeLlmClient`
(fixed replies, counts its calls) and `FaultyLlmClient` (bad output or
throws), plugged in through the same interfaces.

What the AI-generated tests missed, and what changed after critiquing them:
the generated draft only covered happy paths. Review added the error-shape
checks (code and message always strings), impossible dates (`2026-02-30`),
the idempotency conflict (same key, different request is 422; failed
validation is not stored under the key), bad model output (502 with nothing
saved), a subtask of a subtask (400), page numbers beyond the last page
(empty page, total preserved), and the check that a repeated idempotency key
never calls the fake LLM twice. The demo in `Main` also caught a real bug the
tests missed: the rule-based breakdown produced subtasks with empty
descriptions, which validation correctly rejected — the offline strategy now
fills a description.
