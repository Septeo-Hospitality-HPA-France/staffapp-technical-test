# Notes

## 1. Assumptions

- **One open task per accommodation, whatever the dates**: a task to do or in progress blocks any new task on the same
  accommodation, even on another day.
- Tasks are planned for today or later (the server's day). No cancellation (not requested).
- A manager acts on every task of their campsite. An employee starts a task assigned to them or to nobody (it then
  becomes theirs) and completes only their own. A task can be reassigned until it is done.
- Everyone sees all the tasks of their campsite. `X-ESTABLISHMENT-ID` must match the `establishment_id` claim of the
  token; anything of another campsite is treated as nonexistent (404 in the URL, 422 in the body).

## 2. API

Every call needs `Authorization: Bearer <token>` and `X-ESTABLISHMENT-ID`. Errors are problem details (RFC 9457):
400 invalid input, 403 role or ownership, 404, 409 conflicting state, 422 unknown room or employee in the body.

| Endpoint                                                           | Role    | Success, specific errors                                     |
|--------------------------------------------------------------------|---------|--------------------------------------------------------------|
| `POST /api/cleaning-tasks` `{roomId, date, assigneeId?, comment?}` | manager | 201 + `Location`; 409 if the room has an open task           |
| `GET /api/cleaning-tasks?date=&status=&page=&size=`                | all     | 200, page of tasks by day then room (50 by default, 200 max) |
| `GET /api/cleaning-tasks/{id}`                                     | all     | 200                                                          |
| `PUT /api/cleaning-tasks/{id}/assignee` `{staffId}`                | manager | 200; 409 if done                                             |
| `POST /api/cleaning-tasks/{id}/start`                              | all     | 200; 409 unless `TODO`                                       |
| `POST /api/cleaning-tasks/{id}/complete`                           | all     | 200, room cleaned, PMS notified; 409 unless `IN_PROGRESS`    |

## 3. Technical choices

- **Existing code**: `TenantFilter` trusted the header, so anyone could read another campsite: now checked against
  the token (403). `GET /api/rooms/{id}` ignored the campsite and answered 500 for an unknown id: now scoped, 404. The
  JWT signing key was in `application.yml`, hence in production and in the repository (forgeable manager tokens): it
  now comes from `APP_SECURITY_JWT_SECRET`.
- **Rules enforced by the database**, also under concurrent requests: partial unique index (one open task per room),
  composite foreign keys (room and assignee in the campsite of the task), `CHECK` on the status. The service checks
  first for a clear 409; the index catches the race.
- **Status changes in the entity**, unit tested; `@Version` against simultaneous changes; `@PreAuthorize` on the
  manager-only service methods.
- **List**: mandatory paging, one query per page (entity graph), only the given filters (`Specification`), so that the
  indexes on `(establishment_id, scheduled_date)` and `(establishment_id, status)` are used.
- **PMS, transactional outbox**: completing a task writes a `pms_notification` row in the same transaction as `DONE`.
  A rollback sends nothing, so the PMS is never told that a dirty room is clean, and a PMS outage neither fails the
  cleaning nor loses the notification. A relay sends the pending rows every 5 s and retries the failures without
  holding the others back (`FOR UPDATE SKIP LOCKED` for several instances). Rejected: calling the PMS after the
  commit, which loses the notification whenever the PMS is down.
- **Tests**: 66, mostly integration tests (MockMvc, PostgreSQL with Testcontainers), written before the code; every
  forbidden action has its own test.

## 4. AI usage

- Claude Code (Opus 5.5) in VS Code: review of the existing code, design proposals, code, tests and these notes, test
  first, one commit per step.
- It proposed answers to the open points; I chose the interpretation of "never two open tasks".
- Mistakes caught by the compiler, the tests or the test reports, then fixed: a JPQL `:date is null` filter that
  PostgreSQL rejects (now a `Specification`), a nested test class named `List` that hid `java.util.List`, two test
  methods with the same name that Surefire merged in its reports.

## 5. To do

- **Product**: cancel or reschedule a task (one planned by mistake blocks the room); the campsite's time zone; who
  planned a task; a "my tasks" filter.
- **PMS**: order of the notifications of a room after a failure (the PMS should keep the latest `cleanedAt`);
  growing delay and alerting after repeated failures; purge of the sent notifications.
- **Existing code, left aside**: demo data loaded by a regular migration, hence in production; database password in
  `application.yml`; `/dev/tokens` protected only by the `dev` profile; HS256 shared key without issuer or audience
  check.
- **Tests**: the optimistic lock under concurrent requests.
