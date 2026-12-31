package com.staffapp.housekeeping.cleaning;

import static com.staffapp.housekeeping.ApiRequests.as;
import static com.staffapp.housekeeping.DemoData.ALICE;
import static com.staffapp.housekeeping.DemoData.BOB;
import static com.staffapp.housekeeping.DemoData.CLAIRE;
import static com.staffapp.housekeeping.DemoData.ESTABLISHMENT_A;
import static com.staffapp.housekeeping.DemoData.ROOM_A01;
import static com.staffapp.housekeeping.DemoData.ROOM_A02;
import static com.staffapp.housekeeping.DemoData.ROOM_A03;
import static com.staffapp.housekeeping.DemoData.ROOM_B01;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.staffapp.housekeeping.IntegrationTest;
import com.staffapp.housekeeping.TestJwtFactory;
import com.staffapp.housekeeping.tenant.TenantFilter;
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
import org.springframework.http.HttpHeaders;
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
        jdbc.update("DELETE FROM pms_notification");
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
        @DisplayName("The Location header points to the new task, without the query string of the request")
        void theLocationHeaderPointsToTheNewTask() throws Exception {
            var response = mockMvc.perform(post("/api/cleaning-tasks").queryParam("source", "app").with(as("marc"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"roomId": %d, "date": "%s"}""".formatted(ROOM_A01, TOMORROW)))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse();

            long id = ((Number) JsonPath.read(response.getContentAsString(), "$.id")).longValue();
            assertThat(response.getHeader("Location")).isEqualTo("http://localhost/api/cleaning-tasks/" + id);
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
        @DisplayName("Cannot plan the cleaning of an unknown room")
        void cannotPlanAnUnknownRoom() throws Exception {
            plan("marc", 999L, TOMORROW, null, null)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value("Room 999 not found"));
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
        @DisplayName("Accepts a day one year ahead, rejects the day after")
        void acceptsADayOneYearAheadRejectsTheDayAfter() throws Exception {
            var inOneYear = LocalDate.now().plusYears(1);

            plan("marc", ROOM_A01, inOneYear, null, null).andExpect(status().isCreated());
            plan("marc", ROOM_A02, inOneYear.plusDays(1), null, null)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("date: must be within one year from today"));
        }

        @Test
        @DisplayName("Rejects an absurd day with a 400, not a server error")
        void rejectsAnAbsurdDay() throws Exception {
            plan("marc", ROOM_A01, LocalDate.of(10_000_000, 1, 1), null, null)
                    .andExpect(status().isBadRequest());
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

    @Nested
    @DisplayName("Doing the cleaning: POST /api/cleaning-tasks/{id}/start, then /complete")
    class DoTheCleaning {

        @Test
        @DisplayName("The assignee starts then finishes the cleaning, and the room is marked as cleaned")
        void theAssigneeStartsThenFinishesTheCleaning() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);

            start("alice", id)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                    .andExpect(jsonPath("$.startedAt").isNotEmpty());
            var body = complete("alice", id)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("DONE"))
                    .andReturn().getResponse().getContentAsString();

            String doneAt = JsonPath.read(body, "$.doneAt");
            mockMvc.perform(get("/api/rooms/{id}", ROOM_A01).with(as("alice")))
                    .andExpect(jsonPath("$.lastCleanedAt").value(doneAt));
        }

        @Test
        @DisplayName("An employee who starts a task assigned to nobody gets it")
        void anEmployeeWhoStartsAnUnassignedTaskGetsIt() throws Exception {
            var id = planTask("marc", ROOM_A01, null);

            start("bob", id)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.assignee.id").value(BOB));
        }

        @Test
        @DisplayName("A task cannot be done without being started, and the room stays dirty")
        void aTaskCannotBeDoneWithoutBeingStarted() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);

            complete("alice", id)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(containsString("its status is TODO, expected IN_PROGRESS")));
            mockMvc.perform(get("/api/rooms/{id}", ROOM_A01).with(as("alice")))
                    .andExpect(jsonPath("$.lastCleanedAt").value(nullValue()));
        }

        @Test
        @DisplayName("A task cannot be started twice")
        void aTaskCannotBeStartedTwice() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);
            start("alice", id).andExpect(status().isOk());

            start("alice", id).andExpect(status().isConflict());
        }

        @Test
        @DisplayName("A done task cannot be started or done again")
        void aDoneTaskCannotBeStartedOrDoneAgain() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);
            start("alice", id).andExpect(status().isOk());
            complete("alice", id).andExpect(status().isOk());

            start("alice", id).andExpect(status().isConflict());
            complete("alice", id).andExpect(status().isConflict());
        }

        @Test
        @DisplayName("An employee cannot start a task assigned to someone else")
        void anEmployeeCannotStartATaskAssignedToSomeoneElse() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);

            start("bob", id)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.detail").value("Task " + id + " is assigned to someone else"));
        }

        @Test
        @DisplayName("An employee cannot finish a task assigned to someone else")
        void anEmployeeCannotFinishATaskAssignedToSomeoneElse() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);
            start("alice", id).andExpect(status().isOk());

            complete("bob", id).andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("A manager can start and finish any task of their campsite")
        void aManagerCanStartAndFinishAnyTask() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);

            start("marc", id)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.assignee.id").value(ALICE));
            complete("marc", id).andExpect(status().isOk());
        }

        @Test
        @DisplayName("A valid token without a staff record in the campsite cannot start a task")
        void aTokenWithoutAStaffRecordCannotStartATask() throws Exception {
            var id = planTask("marc", ROOM_A01, null);

            mockMvc.perform(post("/api/cleaning-tasks/{id}/start", id)
                            .header(HttpHeaders.AUTHORIZATION,
                                    "Bearer " + TestJwtFactory.token("ghost", ESTABLISHMENT_A, "STAFF"))
                            .header(TenantFilter.ESTABLISHMENT_HEADER, ESTABLISHMENT_A))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.detail").value("You are not an employee of this establishment"));
        }

        @Test
        @DisplayName("Another campsite cannot start the task")
        void anotherCampsiteCannotStartTheTask() throws Exception {
            var id = planTask("marc", ROOM_A01, null);

            start("claire", id).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Another campsite cannot finish the task")
        void anotherCampsiteCannotFinishTheTask() throws Exception {
            var id = planTask("marc", ROOM_A01, null);
            start("alice", id).andExpect(status().isOk());

            complete("nina", id).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Once the task is done, a new cleaning can be planned on the room")
        void onceTheTaskIsDoneANewCleaningCanBePlanned() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);
            start("alice", id).andExpect(status().isOk());
            complete("alice", id).andExpect(status().isOk());

            plan("marc", ROOM_A01, TOMORROW, null, null).andExpect(status().isCreated());
        }

    }

    @Nested
    @DisplayName("Assigning a task later: PUT /api/cleaning-tasks/{id}/assignee")
    class Assign {

        @Test
        @DisplayName("A manager assigns a task planned without assignee")
        void aManagerAssignsATaskPlannedWithoutAssignee() throws Exception {
            var id = planTask("marc", ROOM_A01, null);

            assign("marc", id, ALICE)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.assignee.id").value(ALICE))
                    .andExpect(jsonPath("$.assignee.firstName").value("Alice"));
        }

        @Test
        @DisplayName("A manager hands a task in progress over to another employee, who can finish it")
        void aManagerHandsATaskInProgressOver() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);
            start("alice", id).andExpect(status().isOk());

            assign("marc", id, BOB)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.assignee.id").value(BOB));
            complete("alice", id).andExpect(status().isForbidden());
            complete("bob", id).andExpect(status().isOk());
        }

        @Test
        @DisplayName("An employee cannot assign a task")
        void anEmployeeCannotAssignATask() throws Exception {
            var id = planTask("marc", ROOM_A01, null);

            assign("alice", id, ALICE).andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Cannot assign a task to an employee of another campsite")
        void cannotAssignTheTaskToAnEmployeeOfAnotherCampsite() throws Exception {
            var id = planTask("marc", ROOM_A01, null);

            assign("marc", id, CLAIRE)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value("Employee 4 not found"));
        }

        @Test
        @DisplayName("A done task cannot be assigned anymore")
        void aDoneTaskCannotBeAssignedAnymore() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);
            start("alice", id).andExpect(status().isOk());
            complete("alice", id).andExpect(status().isOk());

            assign("marc", id, BOB).andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Another campsite cannot assign the task")
        void anotherCampsiteCannotAssignTheTask() throws Exception {
            var id = planTask("marc", ROOM_A01, null);

            assign("nina", id, CLAIRE).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Rejects a request without employee")
        void rejectsARequestWithoutEmployee() throws Exception {
            var id = planTask("marc", ROOM_A01, null);

            assign("marc", id, null)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(containsString("staffId")));
        }

        private ResultActions assign(String username, long id, Long staffId) throws Exception {
            return mockMvc.perform(put("/api/cleaning-tasks/{id}/assignee", id).with(as(username))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"staffId": %s}""".formatted(staffId)));
        }
    }

    @Nested
    @DisplayName("Cancelling a task planned by mistake: POST /api/cleaning-tasks/{id}/cancel")
    class Cancel {

        @Test
        @DisplayName("A manager cancels a task to do, and the room can be planned again")
        void aManagerCancelsATaskToDo() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);

            cancel("marc", id)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.cancelledAt").isNotEmpty());
            plan("marc", ROOM_A01, TOMORROW, null, null).andExpect(status().isCreated());
        }

        @Test
        @DisplayName("Cancelling neither marks the room as cleaned nor tells the PMS")
        void cancellingNeitherMarksTheRoomAsCleanedNorTellsThePms() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);

            cancel("marc", id).andExpect(status().isOk());

            mockMvc.perform(get("/api/rooms/{id}", ROOM_A01).with(as("alice")))
                    .andExpect(jsonPath("$.lastCleanedAt").value(nullValue()));
            assertThat(jdbc.queryForObject("SELECT count(*) FROM pms_notification", Long.class)).isZero();
        }

        @Test
        @DisplayName("An employee cannot cancel a task")
        void anEmployeeCannotCancelATask() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);

            cancel("alice", id).andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("A task in progress cannot be cancelled")
        void aTaskInProgressCannotBeCancelled() throws Exception {
            var id = planTask("marc", ROOM_A01, ALICE);
            start("alice", id).andExpect(status().isOk());

            cancel("marc", id)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(containsString("its status is IN_PROGRESS, expected TODO")));
        }

        @Test
        @DisplayName("Another campsite cannot cancel the task")
        void anotherCampsiteCannotCancelTheTask() throws Exception {
            var id = planTask("marc", ROOM_A01, null);

            cancel("nina", id).andExpect(status().isNotFound());
        }

        private ResultActions cancel(String username, long id) throws Exception {
            return mockMvc.perform(post("/api/cleaning-tasks/{id}/cancel", id).with(as(username)));
        }
    }

    @Nested
    @DisplayName("Seeing the day's work: GET /api/cleaning-tasks")
    class ListTasks {

        @Test
        @DisplayName("Lists the tasks of a day, ordered by room")
        void listsTheTasksOfADayOrderedByRoom() throws Exception {
            plan("marc", ROOM_A03, TOMORROW, null, null).andExpect(status().isCreated());
            plan("marc", ROOM_A01, TOMORROW, ALICE, null).andExpect(status().isCreated());
            plan("marc", ROOM_A02, TOMORROW.plusDays(1), null, null).andExpect(status().isCreated());

            mockMvc.perform(get("/api/cleaning-tasks").param("date", TOMORROW.toString()).with(as("alice")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(2))
                    .andExpect(jsonPath("$.items[0].room.number").value("A01"))
                    .andExpect(jsonPath("$.items[0].assignee.firstName").value("Alice"))
                    .andExpect(jsonPath("$.items[1].room.number").value("A03"));
        }

        @Test
        @DisplayName("Lists the tasks of the same room and day in the order they were planned")
        void listsTheTasksOfTheSameRoomAndDayInTheOrderTheyWerePlanned() throws Exception {
            var first = planTask("marc", ROOM_A01, ALICE);
            start("alice", first).andExpect(status().isOk());
            complete("alice", first).andExpect(status().isOk());
            var second = planTask("marc", ROOM_A01, ALICE);

            mockMvc.perform(get("/api/cleaning-tasks").param("date", TOMORROW.toString()).with(as("alice")))
                    .andExpect(jsonPath("$.items[0].id").value(first))
                    .andExpect(jsonPath("$.items[1].id").value(second));
        }

        @Test
        @DisplayName("Only lists the tasks of the current campsite")
        void onlyListsTheTasksOfTheCurrentCampsite() throws Exception {
            plan("marc", ROOM_A01, TOMORROW, null, null).andExpect(status().isCreated());
            plan("nina", ROOM_B01, TOMORROW, null, null).andExpect(status().isCreated());

            mockMvc.perform(get("/api/cleaning-tasks").param("date", TOMORROW.toString()).with(as("alice")))
                    .andExpect(jsonPath("$.totalItems").value(1))
                    .andExpect(jsonPath("$.items[0].room.number").value("A01"));
            mockMvc.perform(get("/api/cleaning-tasks").with(as("claire")))
                    .andExpect(jsonPath("$.totalItems").value(1))
                    .andExpect(jsonPath("$.items[0].room.number").value("B01"));
        }

        @Test
        @DisplayName("Lists the tasks by status, on a day or on all days")
        void listsTheTasksByStatus() throws Exception {
            plan("marc", ROOM_A01, TOMORROW, null, null).andExpect(status().isCreated());
            plan("marc", ROOM_A02, TOMORROW.plusDays(1), null, null).andExpect(status().isCreated());
            var inProgress = planTask("marc", ROOM_A03, BOB);
            start("bob", inProgress).andExpect(status().isOk());

            mockMvc.perform(get("/api/cleaning-tasks").param("status", "IN_PROGRESS").with(as("alice")))
                    .andExpect(jsonPath("$.totalItems").value(1))
                    .andExpect(jsonPath("$.items[0].room.number").value("A03"));
            mockMvc.perform(get("/api/cleaning-tasks").param("status", "TODO").with(as("alice")))
                    .andExpect(jsonPath("$.totalItems").value(2));
            mockMvc.perform(get("/api/cleaning-tasks")
                            .param("date", TOMORROW.toString()).param("status", "TODO").with(as("alice")))
                    .andExpect(jsonPath("$.totalItems").value(1))
                    .andExpect(jsonPath("$.items[0].room.number").value("A01"));
        }

        @Test
        @DisplayName("Pages the tasks")
        void pagesTheTasks() throws Exception {
            plan("marc", ROOM_A01, TOMORROW, null, null).andExpect(status().isCreated());
            plan("marc", ROOM_A02, TOMORROW, null, null).andExpect(status().isCreated());
            plan("marc", ROOM_A03, TOMORROW, null, null).andExpect(status().isCreated());

            mockMvc.perform(get("/api/cleaning-tasks").param("size", "2").with(as("alice")))
                    .andExpect(jsonPath("$.items.length()").value(2))
                    .andExpect(jsonPath("$.page").value(0))
                    .andExpect(jsonPath("$.size").value(2))
                    .andExpect(jsonPath("$.totalItems").value(3))
                    .andExpect(jsonPath("$.totalPages").value(2));
            mockMvc.perform(get("/api/cleaning-tasks").param("page", "1").param("size", "2").with(as("alice")))
                    .andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.items[0].room.number").value("A03"));
        }

        @Test
        @DisplayName("Rejects a page size above 200")
        void rejectsAPageSizeAbove200() throws Exception {
            mockMvc.perform(get("/api/cleaning-tasks").param("size", "201").with(as("alice")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(containsString("size")));
        }

        @Test
        @DisplayName("Rejects an unknown status or a malformed day")
        void rejectsAnUnknownStatusOrAMalformedDay() throws Exception {
            mockMvc.perform(get("/api/cleaning-tasks").param("status", "CLEAN").with(as("alice")))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/cleaning-tasks").param("date", "31/12/2026").with(as("alice")))
                    .andExpect(status().isBadRequest());
        }
    }

    private ResultActions start(String username, long id) throws Exception {
        return mockMvc.perform(post("/api/cleaning-tasks/{id}/start", id).with(as(username)));
    }

    private ResultActions complete(String username, long id) throws Exception {
        return mockMvc.perform(post("/api/cleaning-tasks/{id}/complete", id).with(as(username)));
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
