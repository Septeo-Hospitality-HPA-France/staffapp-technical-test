package com.staffapp.housekeeping.cleaning;

import static com.staffapp.housekeeping.DemoData.ALICE;
import static com.staffapp.housekeeping.DemoData.CLAIRE;
import static com.staffapp.housekeeping.DemoData.ESTABLISHMENT_A;
import static com.staffapp.housekeeping.DemoData.ROOM_A01;
import static com.staffapp.housekeeping.DemoData.ROOM_B01;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.staffapp.housekeeping.IntegrationTest;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The rules the database enforces on its own, whatever the code that writes to it.
 */
@IntegrationTest
class CleaningTaskSchemaTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void deleteTasks() {
        jdbc.update("DELETE FROM cleaning_task");
    }

    @Test
    @DisplayName("Allows a single open task per room, whatever the dates")
    void allowsASingleOpenTaskPerRoom() {
        insert(ROOM_A01, TODAY, "TODO", null);

        assertThatThrownBy(() -> insert(ROOM_A01, TODAY.plusDays(3), "IN_PROGRESS", null))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_cleaning_task_open_room");
    }

    @Test
    @DisplayName("Allows a new task on a room once the previous ones are done")
    void allowsANewTaskOnceThePreviousOnesAreDone() {
        insert(ROOM_A01, TODAY, "DONE", null);
        insert(ROOM_A01, TODAY, "DONE", null);

        assertThatCode(() -> insert(ROOM_A01, TODAY, "TODO", null)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Allows a new task on a room whose previous task was cancelled")
    void allowsANewTaskOnceThePreviousOneIsCancelled() {
        insert(ROOM_A01, TODAY, "CANCELLED", null);

        assertThatCode(() -> insert(ROOM_A01, TODAY, "TODO", null)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Rejects a room of another establishment")
    void rejectsARoomOfAnotherEstablishment() {
        assertThatThrownBy(() -> insert(ROOM_B01, TODAY, "TODO", null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_cleaning_task_room");
    }

    @Test
    @DisplayName("Rejects an assignee of another establishment")
    void rejectsAnAssigneeOfAnotherEstablishment() {
        assertThatCode(() -> insert(ROOM_A01, TODAY, "DONE", ALICE)).doesNotThrowAnyException();

        assertThatThrownBy(() -> insert(ROOM_A01, TODAY, "TODO", CLAIRE))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_cleaning_task_assignee");
    }

    @Test
    @DisplayName("Rejects an unknown status")
    void rejectsAnUnknownStatus() {
        assertThatThrownBy(() -> insert(ROOM_A01, TODAY, "ARCHIVED", null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_cleaning_task_status");
    }

    /**
     * Inserts a task of establishment A.
     */
    private void insert(Long roomId, LocalDate date, String status, Long assigneeId) {
        jdbc.update("""
                INSERT INTO cleaning_task (establishment_id, room_id, scheduled_date, status, assignee_id, created_at)
                VALUES (?, ?, ?, ?, ?, now())""", ESTABLISHMENT_A, roomId, date, status, assigneeId);
    }
}
