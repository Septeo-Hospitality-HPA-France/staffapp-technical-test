package com.staffapp.housekeeping.cleaning;

import static com.staffapp.housekeeping.ApiRequests.as;
import static com.staffapp.housekeeping.DemoData.ALICE;
import static com.staffapp.housekeeping.DemoData.CLAIRE;
import static com.staffapp.housekeeping.DemoData.ROOM_A01;
import static com.staffapp.housekeeping.DemoData.ROOM_B01;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.staffapp.housekeeping.IntegrationTest;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
class CleaningTaskControllerTest {

    private static final LocalDate TOMORROW = LocalDate.now().plusDays(1);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void deleteTasks() {
        jdbc.update("DELETE FROM cleaning_task");
        jdbc.update("UPDATE room SET last_cleaned_at = NULL");
    }

    @Nested
    @DisplayName("Planning the cleaning: POST /api/cleaning-tasks")
    class Plan {

        @Test
        @DisplayName("A manager plans the cleaning of a room of their campsite")
        void aManagerPlansTheCleaningOfARoom() throws Exception {
            plan("marc", ROOM_A01, TOMORROW, null, "Check the terrace")
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location", matchesPattern(".*/api/cleaning-tasks/\\d+")))
                    .andExpect(jsonPath("$.status").value("TODO"))
                    .andExpect(jsonPath("$.room.number").value("A01"))
                    .andExpect(jsonPath("$.date").value(TOMORROW.toString()))
                    .andExpect(jsonPath("$.assignee").value(nullValue()))
                    .andExpect(jsonPath("$.comment").value("Check the terrace"));
        }

        @Test
        @DisplayName("A manager assigns the task to an employee right away")
        void aManagerAssignsTheTaskRightAway() throws Exception {
            plan("marc", ROOM_A01, TOMORROW, ALICE, "Linen for 6")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.assignee.id").value(ALICE))
                    .andExpect(jsonPath("$.assignee.firstName").value("Alice"));
        }

        @Test
        @DisplayName("An employee cannot plan the cleaning")
        void anEmployeeCannotPlanTheCleaning() throws Exception {
            plan("alice", ROOM_A01, TOMORROW, null, null)
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Cannot plan the cleaning of a room of another campsite")
        void cannotPlanARoomOfAnotherCampsite() throws Exception {
            plan("marc", ROOM_B01, TOMORROW, null, null)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value("Room 11 not found"));
        }

        @Test
        @DisplayName("Cannot assign the task to an employee of another campsite")
        void cannotAssignAnEmployeeOfAnotherCampsite() throws Exception {
            plan("marc", ROOM_A01, TOMORROW, CLAIRE, null)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value("Employee 4 not found"));
        }

        @Test
        @DisplayName("Cannot plan a second open task on a room, even on another day")
        void cannotPlanASecondOpenTaskOnARoom() throws Exception {
            plan("marc", ROOM_A01, TOMORROW, null, null).andExpect(status().isCreated());

            plan("marc", ROOM_A01, TOMORROW.plusDays(3), null, null)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("Room A01 already has an open cleaning task"));
        }

        @Test
        @DisplayName("Plans only one of two simultaneous tasks on the same room")
        void plansOnlyOneOfTwoSimultaneousTasks() throws Exception {
            var start = new CountDownLatch(1);
            Callable<Integer> planA01 = () -> {
                start.await();
                return plan("marc", ROOM_A01, TOMORROW, null, null).andReturn().getResponse().getStatus();
            };
            try (var executor = Executors.newFixedThreadPool(2)) {
                var first = executor.submit(planA01);
                var second = executor.submit(planA01);
                start.countDown();

                assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(201, 409);
            }
        }

        @Test
        @DisplayName("Rejects a day in the past")
        void rejectsADayInThePast() throws Exception {
            plan("marc", ROOM_A01, LocalDate.now().minusDays(1), null, null)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(containsString("date")));
        }

        @Test
        @DisplayName("Rejects a request without room or day")
        void rejectsARequestWithoutRoomOrDay() throws Exception {
            plan("marc", null, null, null, null)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(containsString("date")))
                    .andExpect(jsonPath("$.detail").value(containsString("roomId")));
        }

        @Test
        @DisplayName("Rejects a comment longer than 500 characters")
        void rejectsATooLongComment() throws Exception {
            plan("marc", ROOM_A01, TOMORROW, null, "x".repeat(501))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(containsString("comment")));
        }
    }

    @Nested
    @DisplayName("Reading a task: GET /api/cleaning-tasks/{id}")
    class Read {

        @Test
        @DisplayName("An employee reads a task of their campsite")
        void anEmployeeReadsATaskOfTheirCampsite() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);

            mockMvc.perform(get("/api/cleaning-tasks/{id}", id).with(as("bob")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(id))
                    .andExpect(jsonPath("$.assignee.firstName").value("Alice"));
        }

        @Test
        @DisplayName("Another campsite cannot read the task")
        void anotherCampsiteCannotReadTheTask() throws Exception {
            var id = planTask("marc", ROOM_A01, null);

            mockMvc.perform(get("/api/cleaning-tasks/{id}", id).with(as("nina")))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Cleaning task " + id + " not found"));
        }
    }

    private ResultActions plan(String username, Long roomId, LocalDate date, Long assigneeId, String comment)
            throws Exception {
        return mockMvc.perform(post("/api/cleaning-tasks").with(as(username))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"roomId": %s, "date": %s, "assigneeId": %s, "comment": %s}"""
                        .formatted(roomId, quoted(date), assigneeId, quoted(comment))));
    }

    /**
     * Plans a task for tomorrow and returns its id.
     */
    private long planTask(String manager, Long roomId, Long assigneeId) throws Exception {
        var body = plan(manager, roomId, TOMORROW, assigneeId, null)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private static String quoted(Object value) {
        return value == null ? "null" : "\"" + value + "\"";
    }
}
