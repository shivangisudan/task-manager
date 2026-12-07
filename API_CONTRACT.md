# API Contract

Written by hand. Every operation lives on `api.TaskApi` and returns an
`api.ApiResponse` with a status code and a JSON-style body. If the service is
later exposed over HTTP, this document becomes the OpenAPI file.

## Success bodies

A task object:

```json
{
  "id": 1,
  "title": "Finish quarterly report",
  "description": "Draft, review and send to the team",
  "completed": false,
  "dueDate": "2026-12-20",
  "priority": "HIGH",
  "parentId": null,
  "recurrence": null,
  "createdAt": "2026-12-07T12:23:22",
  "updatedAt": "2026-12-07T12:23:22"
}
```

`dueDate`, `priority`, `parentId` and `recurrence` may be `null`. `priority`
is `LOW`, `MEDIUM` or `HIGH`.

## Operations

### `createTask(TaskRequest request, String idempotencyKey)` -> 201
Creates a task. `idempotencyKey` may be null. With a key, retrying the same
request returns the stored response with **200** and creates nothing; reusing
the key with a different request is a **422**. Only successful responses are
stored, so a client can fix bad input and retry with the same key.
Errors: 400 VALIDATION_ERROR, 422 CONFLICT.

### `getTask(int id)` -> 200
Errors: 404 NOT_FOUND.

### `updateTask(int id, TaskRequest request)` -> 200
Only provided fields change. The same validation rules apply to provided
fields.
Errors: 400 VALIDATION_ERROR, 404 NOT_FOUND.

### `completeTask(int id)` -> 200
Errors: 404 NOT_FOUND.

### `deleteTask(int id)` -> 200
Deletes the task and all its subtasks. Body: `{"deleted": true}`.
Errors: 404 NOT_FOUND.

### `createTaskFromText(String text, String idempotencyKey)` -> 201
Sends the text to the `TaskParser` (LLM, or rule-based offline) and runs the
result through the same validation as `createTask`. The model's output is
never trusted: if it fails validation, nothing is saved and a 502 is
returned. Same idempotency rules as `createTask`.
Errors: 400 VALIDATION_ERROR (blank text), 422 CONFLICT, 502 BAD_GATEWAY,
503 SERVICE_UNAVAILABLE.

### `createSubtask(int parentId, TaskRequest request)` -> 201
Creates a task with `parentId` set. A subtask cannot have subtasks.
Errors: 400 VALIDATION_ERROR (parent is a subtask, or invalid fields),
404 NOT_FOUND.

### `listSubtasks(int parentId)` -> 200
Body: array of task objects.
Errors: 404 NOT_FOUND.

### `breakDownTask(int id, String idempotencyKey)` -> 201
Breaks a task into subtasks via the `BreakdownStrategy`. Every item the model
returns is validated before anything is saved; if any item is invalid, or the
model call fails, nothing is saved and a 502 is returned. A subtask cannot be
broken down. Same idempotency rules as `createTask`.
Body: `{"parentId": 1, "subtasks": [ ...task objects... ]}`.
Errors: 400 VALIDATION_ERROR (subtask), 404 NOT_FOUND, 422 CONFLICT,
502 BAD_GATEWAY, 503 SERVICE_UNAVAILABLE.

### `listTasks(TaskQuery query)` -> 200
Filtering, search, sorting and pagination in one call. `TaskQuery` is built
with `TaskQuery.Builder`; all fields optional:

| Field | Values | Default |
| --- | --- | --- |
| `completed` | `"true"` / `"false"` | no filter |
| `priority` | `LOW` / `MEDIUM` / `HIGH` | no filter |
| `dueBefore` | ISO date, inclusive | no filter |
| `search` | case-insensitive substring on title + description | no filter |
| `sortBy` | `createdAt`, `dueDate`, `priority`, `title` | `createdAt` |
| `order` | `asc`, `desc` | `asc` |
| `page` | 0-based | 0 |
| `size` | >= 1 | 20 |

Body: `{"items": [ ... ], "page": 0, "size": 20, "total": 42}`. A page beyond
the last page returns an empty `items` array with the true `total`.
Errors: 400 VALIDATION_ERROR (bad field values).

## Error response

Every error uses exactly this shape. `code` and `message` are always strings;
`details` is a (possibly empty) array of field issues.

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Validation failed",
    "details": [{ "field": "title", "issue": "must not be empty" }]
  }
}
```

| Status | Code | When |
| --- | --- | --- |
| 400 | VALIDATION_ERROR | invalid input (blank title/description, bad `completed`, impossible date, bad priority, blank text, subtask rules) |
| 404 | NOT_FOUND | no task with the requested id |
| 422 | CONFLICT | idempotency key reused with a different request |
| 500 | INTERNAL_ERROR | any unexpected failure, same shape |
| 502 | BAD_GATEWAY | the LLM call failed/timed out, or its output failed validation (nothing is saved) |
| 503 | SERVICE_UNAVAILABLE | no LLM API key configured (`LLM_API_KEY`) |
