package com.staffapp.housekeeping.pms;

import static com.staffapp.housekeeping.ApiRequests.as;
import static com.staffapp.housekeeping.DemoData.ALICE;
import static com.staffapp.housekeeping.DemoData.ROOM_A01;
import static com.staffapp.housekeeping.DemoData.ROOM_A02;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.staffapp.housekeeping.IntegrationTest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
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
 * that time. The scheduled relay is disabled in the tests (application-test.yml): they run it themselves.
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

    @Autowired
    private PmsNotificationRelay relay;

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

    @Test
    @DisplayName("The relay tells the PMS once the cleaning is committed, then never again")
    void theRelayTellsThePmsOnce() throws Exception {
        var doneAt = cleanRoomA01();

        relay.sendPending();
        verify(pmsClient).notifyRoomCleaned(ROOM_A01, doneAt);
        assertThat(pendingNotifications()).isZero();

        relay.sendPending();
        verifyNoMoreInteractions(pmsClient);
    }

    @Test
    @DisplayName("A notification the PMS did not receive stays pending and is sent on the next run")
    void aNotificationThePmsDidNotReceiveIsSentOnTheNextRun() {
        record(ROOM_A01, CLEANED_AT);
        doThrow(new IllegalStateException("PMS unreachable")).when(pmsClient).notifyRoomCleaned(any(), any());

        relay.sendPending();
        var notification = notificationOf(ROOM_A01);
        assertThat(notification.get("sent_at")).isNull();
        assertThat(notification.get("attempts")).isEqualTo(1);
        assertThat((String) notification.get("last_error")).contains("PMS unreachable");

        // The PMS is back
        reset(pmsClient);
        relay.sendPending();
        verify(pmsClient).notifyRoomCleaned(ROOM_A01, CLEANED_AT);
        notification = notificationOf(ROOM_A01);
        assertThat(notification.get("sent_at")).isNotNull();
        assertThat(notification.get("attempts")).isEqualTo(2);
        assertThat(notification.get("last_error")).isNull();
    }

    @Test
    @DisplayName("A notification the PMS refuses does not hold the others back")
    void aRefusedNotificationDoesNotHoldTheOthersBack() {
        record(ROOM_A01, CLEANED_AT);
        record(ROOM_A02, CLEANED_AT.plusSeconds(60));
        doThrow(new IllegalStateException("Unknown room")).when(pmsClient).notifyRoomCleaned(eq(ROOM_A01), any());

        relay.sendPending();

        verify(pmsClient).notifyRoomCleaned(ROOM_A02, CLEANED_AT.plusSeconds(60));
        assertThat(notificationOf(ROOM_A01).get("sent_at")).isNull();
        assertThat(notificationOf(ROOM_A02).get("sent_at")).isNotNull();
    }

    @Test
    @DisplayName("Notifications that keep failing do not hold the new ones back, even beyond a batch")
    void notificationsThatKeepFailingDoNotHoldTheNewOnesBack() {
        // More refused notifications than a batch of the relay (100), all older than the healthy one
        for (int i = 0; i < 101; i++) {
            record(ROOM_A01, CLEANED_AT.plusSeconds(i));
        }
        record(ROOM_A02, CLEANED_AT.plusSeconds(3600));
        doThrow(new IllegalStateException("Unknown room")).when(pmsClient).notifyRoomCleaned(eq(ROOM_A01), any());

        relay.sendPending();
        relay.sendPending();

        verify(pmsClient).notifyRoomCleaned(ROOM_A02, CLEANED_AT.plusSeconds(3600));
        assertThat(notificationOf(ROOM_A02).get("sent_at")).isNotNull();
    }

    private void record(Long roomId, Instant cleanedAt) {
        transaction.executeWithoutResult(status -> pmsNotifier.roomCleaned(roomId, cleanedAt));
    }

    private Map<String, Object> notificationOf(Long roomId) {
        return jdbc.queryForMap("SELECT sent_at, attempts, last_error FROM pms_notification WHERE room_id = ?", roomId);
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
