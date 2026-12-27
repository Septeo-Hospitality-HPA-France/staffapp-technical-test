package com.staffapp.housekeeping.task;

import com.staffapp.housekeeping.TestcontainersConfiguration;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class TaskServiceTest {

    @Autowired private TaskService service;
    @Autowired private CleaningTaskRepository repository;
    @Autowired private JdbcTemplate jdbc;

    private Task input(Long roomId, Long assigneeId) {
        return new Task(roomId, LocalDate.of(2026, 12, 28), assigneeId, "Terrasse");
    }

    @Test
    void createsTodoWithAssignee() {
        CleaningTask task = service.createTask(input(1L, 1L), 1L);
        repository.flush();
        assertNotNull(task.getId());
        assertEquals(Status.TODO, task.getStatus());
        assertEquals(1L, task.getRoom().getId());
        assertEquals(1L, task.getAssignee().getId());
        assertEquals("Terrasse", task.getComment());
        assertEquals(input(1L, 1L).scheduledDate(), task.getScheduledDate());
    }

    @Test
    void createsWithoutAssignee() {
        assertNull(service.createTask(input(1L, null), 1L).getAssignee());
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"TODO", "IN_PROGRESS"})
    void rejectsOpenTaskEvenOnAnotherDate(Status status) {
        insertTask(status);
        var error = assertThrows(ResponseStatusException.class,
                () -> service.createTask(input(1L, null), 1L));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals(1, repository.count());
    }

    @Test
    void allowsNewTaskAfterDone() {
        insertTask(Status.DONE);
        assertEquals(Status.TODO, service.createTask(input(1L, null), 1L).getStatus());
        assertEquals(2, repository.count());
    }

    @ParameterizedTest
    @ValueSource(longs = {11L, 999L})
    void rejectsRoomOutsideEstablishmentOrMissing(Long roomId) {
        var error = assertThrows(ResponseStatusException.class,
                () -> service.createTask(input(roomId, null), 1L));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        assertEquals(0, repository.count());
    }

    @ParameterizedTest
    @ValueSource(longs = {4L, 999L})
    void rejectsAssigneeOutsideEstablishmentOrMissing(Long assigneeId) {
        var error = assertThrows(ResponseStatusException.class,
                () -> service.createTask(input(1L, assigneeId), 1L));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        assertEquals(0, repository.count());
    }

    private void insertTask(Status status) {
        jdbc.update("INSERT INTO cleaning_task (room_id, scheduled_date, status) VALUES (?, ?, ?)",
                1L, LocalDate.of(2026, 12, 27), status.name());
    }

    @Test
    void endsInProgressTaskAndMarksRoomCleaned() {
        insertTask(Status.IN_PROGRESS);
        Long taskId = jdbc.queryForObject("SELECT id FROM cleaning_task WHERE room_id = 1", Long.class);
        var before = java.time.Instant.now().minusSeconds(1);

        CleaningTask task = service.terminateTask(taskId, 1L);
        repository.flush();

        assertEquals(Status.DONE, task.getStatus());
        assertEquals("DONE", jdbc.queryForObject("SELECT status FROM cleaning_task WHERE id = ?", String.class, taskId));
        var cleanedAt = jdbc.queryForObject("SELECT last_cleaned_at FROM room WHERE id = 1", java.sql.Timestamp.class);
        assertNotNull(cleanedAt);
        assertFalse(cleanedAt.toInstant().isBefore(before));
        assertFalse(cleanedAt.toInstant().isAfter(java.time.Instant.now().plusSeconds(1)));
        assertEquals(task.getRoom().getLastCleanedAt().truncatedTo(java.time.temporal.ChronoUnit.MILLIS),
                cleanedAt.toInstant().truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"TODO", "DONE"})
    void rejectsTerminationUnlessInProgress(Status status) {
        insertTask(status);
        Long taskId = jdbc.queryForObject("SELECT id FROM cleaning_task WHERE room_id = 1", Long.class);
        var previousCleanedAt = jdbc.queryForObject("SELECT last_cleaned_at FROM room WHERE id = 1", java.sql.Timestamp.class);

        var error = assertThrows(ResponseStatusException.class, () -> service.terminateTask(taskId, 1L));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        repository.flush();
        assertEquals(status.name(), jdbc.queryForObject("SELECT status FROM cleaning_task WHERE id = ?", String.class, taskId));
        assertEquals(previousCleanedAt, jdbc.queryForObject("SELECT last_cleaned_at FROM room WHERE id = 1", java.sql.Timestamp.class));
    }

    @Test
    void rejectsTerminationOutsideEstablishment() {
        insertTask(Status.IN_PROGRESS);
        Long taskId = jdbc.queryForObject("SELECT id FROM cleaning_task WHERE room_id = 1", Long.class);

        var error = assertThrows(ResponseStatusException.class, () -> service.terminateTask(taskId, 2L));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        assertEquals("IN_PROGRESS", jdbc.queryForObject("SELECT status FROM cleaning_task WHERE id = ?", String.class, taskId));
    }

    @Test
    void rejectsTerminationOfMissingTask() {
        var error = assertThrows(ResponseStatusException.class, () -> service.terminateTask(Long.MAX_VALUE, 1L));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"TODO", "IN_PROGRESS"})
    void databaseRejectsSecondOpenTask(Status status) {
        insertTask(status);
        assertThrows(DuplicateKeyException.class, () -> insertTask(Status.TODO));
    }

    @Test
    void databaseAllowsMultipleCompletedTasks() {
        insertTask(Status.DONE);
        insertTask(Status.DONE);
        assertEquals(Status.TODO, service.createTask(input(1L, null), 1L).getStatus());
        assertEquals(3, repository.count());
    }
}
