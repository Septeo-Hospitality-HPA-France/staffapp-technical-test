# Notes

## 1. Assumptions

- **One open task (to do or in progress) per accommodation, whatever the dates.** A task planned by mistake is
  cancelled, never completed.
- Tasks are planned from today to one year ahead (the server's day), and may be done earlier.
- Managers act on every task of their campsite. Employees start the tasks assigned to them or to nobody, and complete
  their own. A task assigned to nobody goes to whoever starts it. Tasks can be reassigned until done.
- Everyone sees the tasks and the staff of their campsite. `X-ESTABLISHMENT-ID` must match the token; data of another
  campsite is treated as nonexistent (404 in the URL, 422 in the body).
- The PMS is notified within seconds, at least once, and keeps the latest `cleanedAt` of a room.

## 2. API

Headers `Authorization: Bearer <token>` and `X-ESTABLISHMENT-ID`. Errors are problem details (RFC 9457): 400, 403,
404, 409 conflicting state, 422 unknown reference in the body; an invalid token gets an empty 401.

| Endpoint                                                           | Role    | Success, specific errors                                  |
|--------------------------------------------------------------------|---------|-----------------------------------------------------------|
| `POST /api/cleaning-tasks` `{roomId, date, assigneeId?, comment?}` | manager | 201 + `Location`; 409 if the room has an open task        |
| `GET /api/cleaning-tasks?date=&status=&page=&size=`                | all     | 200, by day then room (50 per page, 200 max)              |
| `GET /api/cleaning-tasks/{id}`                                     | all     | 200                                                       |
| `PUT /api/cleaning-tasks/{id}/assignee` `{staffId}`                | manager | 200; 409 unless `TODO` or `IN_PROGRESS`                   |
| `POST /api/cleaning-tasks/{id}/start`                              | all     | 200; 409 unless `TODO`                                    |
| `POST /api/cleaning-tasks/{id}/complete`                           | all     | 200, room cleaned, PMS notified; 409 unless `IN_PROGRESS` |
| `POST /api/cleaning-tasks/{id}/cancel`                             | manager | 200, PMS not notified; 409 unless `TODO`                  |
| `GET /api/staff`                                                   | all     | 200, staff of the campsite                                |

## 3. Technical choices

- **Existing code**: `TenantFilter` trusted the header and skipped encoded paths: now checked against the token (403).
  `GET /api/rooms/{id}` ignored the campsite: now scoped (404, not 500). The JWT signing key moved from
  `application.yml` to `APP_SECURITY_JWT_SECRET`.
- **Rules enforced by the database**, even under concurrent requests: partial unique index (one open task per room),
  composite foreign keys (room and assignee in the campsite of the task), `CHECK` on the status. The service checks
  first, for a clear 409.
- **Status changes in the entity** (unit tested), `@Version` against simultaneous changes, `@PreAuthorize` on the
  manager-only methods.
- **List**: mandatory paging, no N+1 (one query per page, plus the count), only the given filters.
- **PMS, transactional outbox**: completing a task writes a notification in the same transaction: a rolled-back
  cleaning is never announced, a PMS outage loses nothing. A relay sends the pending notifications every 5 s, the least
  attempted first, and retries the failures (`FOR UPDATE SKIP LOCKED` for several instances). Rejected: calling the
  PMS after the commit, which loses the notification whenever the PMS is down.
- **Tests**: 90, mostly integration tests (MockMvc, Testcontainers), one per forbidden action.

## 4. AI usage

- Claude Code (Opus 5.5): review of the existing code, design, code, tests and these notes, test first, one commit
  per step.
- It proposed answers to the open points, and a second agent reviewed the result: I chose the reading of "never two
  open tasks" and the findings to fix (`feature/review-fixes`).
- Mistakes caught by the compiler, the tests or the review, then fixed: a JPQL filter that PostgreSQL rejects, a test
  class hiding `java.util.List`, a relay blocked by 100 refused notifications, a tenant check skipped by encoded paths.

## 5. To do

- **Product**: the campsite's time zone; who planned and who completed a task; a "my tasks" filter.
- **PMS**: drop the notifications superseded by a newer one; growing delay, maximum attempts, alerting; a short
  transaction per sending, with a client timeout; purge.
- **API**: responses and roles in Swagger; 401 as a problem detail; manager-only URL rules (403 before the validation).
- **Existing code, left aside**: demo data in a regular migration, hence in production; database password in
  `application.yml`; `/dev/tokens` protected only by the `dev` profile; tokens without `exp` or role accepted; HS256
  key without issuer or audience check.
