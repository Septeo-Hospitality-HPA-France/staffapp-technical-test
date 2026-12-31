package com.staffapp.housekeeping.cleaning;

import static com.staffapp.housekeeping.ApiRequests.as;
import static com.staffapp.housekeeping.DemoData.ALICE;
import static com.staffapp.housekeeping.DemoData.ESTABLISHMENT_A;
import static com.staffapp.housekeeping.DemoData.ROOM_A01;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.staffapp.housekeeping.IntegrationTest;
import com.staffapp.housekeeping.security.CurrentUser;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Two people change the same task at the same time: the change committed second is refused instead of overwriting the
 * first one (optimistic locking). The API answers it with a 409.
 */
@IntegrationTest
class CleaningTaskConcurrentChangeTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private CleaningTaskService cleaningTaskService;

    @BeforeEach
    void deleteTasks() {
        jdbc.update("DELETE FROM pms_notification");
        jdbc.update("DELETE FROM cleaning_task");
    }

    @Test
    @DisplayName("Of two simultaneous starts of a task, the one committed second is refused")
    void ofTwoSimultaneousStartsTheOneCommittedSecondIsRefused() throws Exception {
        var id = planUnassignedTask();
        var bobHasReadTheTask = new CountDownLatch(1);
        var aliceHasStartedTheTask = new CountDownLatch(1);

        try (var executor = Executors.newSingleThreadExecutor()) {
            // Bob reads the task while it is still to do, and starts it once alice has started it in the meantime
            var bob = executor.submit(() -> transaction.executeWithoutResult(status -> {
                cleaningTaskService.get(id, ESTABLISHMENT_A);
                bobHasReadTheTask.countDown();
                await(aliceHasStartedTheTask);
                cleaningTaskService.start(id, ESTABLISHMENT_A, new CurrentUser("bob", false));
            }));
            await(bobHasReadTheTask);
            mockMvc.perform(post("/api/cleaning-tasks/{id}/start", id).with(as("alice")))
                    .andExpect(status().isOk());
            aliceHasStartedTheTask.countDown();

            assertThatThrownBy(bob::get).hasCauseInstanceOf(OptimisticLockingFailureException.class);
        }
        mockMvc.perform(get("/api/cleaning-tasks/{id}", id).with(as("marc")))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.assignee.id").value(ALICE));
    }

    private long planUnassignedTask() throws Exception {
        var body = mockMvc.perform(post("/api/cleaning-tasks").with(as("marc"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomId": %d, "date": "%s"}""".formatted(ROOM_A01, LocalDate.now())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).as("waited for the other change").isTrue();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }
}
