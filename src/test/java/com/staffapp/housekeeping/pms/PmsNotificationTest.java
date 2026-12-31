package com.staffapp.housekeeping.pms;

import static com.staffapp.housekeeping.ApiRequests.as;
import static com.staffapp.housekeeping.DemoData.ALICE;
import static com.staffapp.housekeeping.DemoData.ROOM_A01;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.staffapp.housekeeping.IntegrationTest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The PMS is told that a room is clean only once the cleaning is committed, and is told even if it was unreachable at
 * that time.
 */
@IntegrationTest
class PmsNotificationTest {

    private static final Instant CLEANED_AT = Instant.parse("2026-07-14T10:30:00Z");

    @MockitoBean
    private PmsClient pmsClient;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private PmsNotifier pmsNotifier;

    @BeforeEach
    void deleteTasksAndNotifications() {
        jdbc.update("DELETE FROM pms_notification");
        jdbc.update("DELETE FROM cleaning_task");
        jdbc.update("UPDATE room SET last_cleaned_at = NULL");
    }

    @Test
    @DisplayName("Completing a cleaning records a notification for the PMS, without calling it during the request")
    void completingACleaningRecordsANotification() throws Exception {
        var doneAt = cleanRoomA01();

        assertThat(jdbc.queryForObject("SELECT room_id FROM pms_notification", Long.class)).isEqualTo(ROOM_A01);
        assertThat(jdbc.queryForObject("SELECT cleaned_at FROM pms_notification", OffsetDateTime.class).toInstant())
                .isEqualTo(doneAt);
        assertThat(jdbc.queryForObject("SELECT sent_at FROM pms_notification", OffsetDateTime.class)).isNull();
        verify(pmsClient, never()).notifyRoomCleaned(any(), any());
    }

    @Test
    @DisplayName("A cleaning that cannot be completed records nothing")
    void aCleaningThatCannotBeCompletedRecordsNothing() throws Exception {
        var id = planRoomA01();

        // Not started: refused
        mockMvc.perform(post("/api/cleaning-tasks/{id}/complete", id).with(as("alice")))
                .andExpect(status().isConflict());

        assertThat(pendingNotifications()).isZero();
    }

    @Test
    @DisplayName("Nothing is recorded if the transaction that cleans the room rolls back")
    void nothingIsRecordedIfTheTransactionRollsBack() {
        transaction.executeWithoutResult(status -> {
            pmsNotifier.roomCleaned(ROOM_A01, CLEANED_AT);
            status.setRollbackOnly();
        });

        assertThat(pendingNotifications()).isZero();
    }

    @Test
    @DisplayName("Refuses to record a notification outside of the transaction that cleans the room")
    void refusesToRecordANotificationOutsideOfATransaction() {
        assertThatThrownBy(() -> pmsNotifier.roomCleaned(ROOM_A01, CLEANED_AT))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private long pendingNotifications() {
        return jdbc.queryForObject("SELECT count(*) FROM pms_notification WHERE sent_at IS NULL", Long.class);
    }

    /**
     * Plans, starts and completes the cleaning of room A01, and returns the time it was done.
     */
    private Instant cleanRoomA01() throws Exception {
        var id = planRoomA01();
        mockMvc.perform(post("/api/cleaning-tasks/{id}/start", id).with(as("alice")))
                .andExpect(status().isOk());
        var body = mockMvc.perform(post("/api/cleaning-tasks/{id}/complete", id).with(as("alice")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return Instant.parse(JsonPath.read(body, "$.doneAt"));
    }

    private long planRoomA01() throws Exception {
        var body = mockMvc.perform(post("/api/cleaning-tasks").with(as("marc"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomId": %d, "date": "%s", "assigneeId": %d}"""
                                .formatted(ROOM_A01, LocalDate.now(), ALICE)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
