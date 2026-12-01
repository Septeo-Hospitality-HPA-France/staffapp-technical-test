# Cleaning tasks

## Assumptions
- A room can have only one open task at a time, regardless of planned date; `DONE` frees it for another task.
- Any staff member or manager in the campsite may start or complete its tasks, including unassigned work. Only managers plan tasks.
- The front-end tenant header must match the signed JWT establishment claim. A foreign room or employee is returned as not found.
- A task is planned for a campsite-local calendar date; the API stores it as `DATE`. Comments are optional and limited to 500 characters.

## API
- `POST /api/cleaning-tasks` (manager): `{roomId, cleaningDate, assignedTo?, comment?}`; returns `201` and the task.
- `GET /api/cleaning-tasks?date=&status=&page=0&size=50`: tenant-scoped, paginated list; `size` is limited to 100.
- `PATCH /api/cleaning-tasks/{id}/assignment` (manager): `{assignedTo}` assigns an unstarted task to a campsite employee.
- `PATCH /api/cleaning-tasks/{id}/start` then `PATCH /api/cleaning-tasks/{id}/complete`: returns the updated task. Completion updates `room.last_cleaned_at` and calls the PMS. Invalid transitions / duplicate open tasks return `409`; inaccessible resources return `404`.

## Technical choices
- Added a `cleaning_task` table with timestamps, optimistic versioning, status constraints, tenant scope through its room, and a PostgreSQL partial unique index for concurrent duplicate prevention.
- Completion saves task and room state in one database transaction and notifies the existing `PmsClient`; a notification failure rolls the transaction back.
- Fixed room-by-id tenant leakage and reject a tenant header that does not match the JWT. Added scoped assignment lookup, manager-only planning, validation, and problem-detail errors.

## AI usage
- ChatGPT helped inspect the starter code, implement the feature, and draft tests and notes. Review every change and be ready to explain it; no work was delegated to another person or agent.

## To do
- Run `./mvnw clean test` in an environment with Docker; Docker is unavailable in this workspace, so Testcontainers could not be run here.
- The supplied ZIP omitted `.git` and the remote is inaccessible here. The local branch is based on an imported snapshot, not the original history; apply these commits to the original repository and open the required PR.
- For production delivery guarantees, replace the synchronous PMS call with a transactional outbox, retries, and idempotent event handling. Review other existing endpoints for authorization conventions as the API grows.
