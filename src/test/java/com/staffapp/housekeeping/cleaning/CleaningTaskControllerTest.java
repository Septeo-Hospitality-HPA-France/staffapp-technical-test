package com.staffapp.housekeeping.cleaning;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.staffapp.housekeeping.TestJwtFactory;
import com.staffapp.housekeeping.TestcontainersConfiguration;
import com.staffapp.housekeeping.tenant.TenantFilter;
import com.staffapp.housekeeping.pms.PmsClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CleaningTaskControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CleaningTaskRepository taskRepository;

    @MockitoBean
    private PmsClient pmsClient;

    @BeforeEach
    void clearTasks() {
        taskRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("Only a manager can plan a cleaning task")
    void staffCannotPlanTask() throws Exception {
        mockMvc.perform(post("/api/cleaning-tasks")
                        .headers(headers("alice", 1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(1, "alice")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Rejects a tenant header that does not match the JWT")
    void rejectsTenantHeaderMismatch() throws Exception {
        mockMvc.perform(get("/api/rooms")
                        .headers(headers("alice", 2L)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("A room id from another campsite is hidden")
    void doesNotExposeRoomFromAnotherEstablishment() throws Exception {
        mockMvc.perform(get("/api/rooms/11")
                        .headers(headers("alice", 1L)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Rejects assigning a task to an employee from another campsite")
    void doesNotAssignAcrossEstablishments() throws Exception {
        mockMvc.perform(post("/api/cleaning-tasks")
                        .headers(headers("marc", 1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(1, "claire")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("A campsite cannot access another campsite's task")
    void doesNotExposeTaskFromAnotherEstablishment() throws Exception {
        long id = createTask(6);
        mockMvc.perform(patch("/api/cleaning-tasks/{id}/start", id)
                        .headers(headers("claire", 2L)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Enforces one open task per room")
    void rejectsSecondOpenTaskForRoom() throws Exception {
        mockMvc.perform(post("/api/cleaning-tasks")
                        .headers(headers("marc", 1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(1, null)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/cleaning-tasks")
                        .headers(headers("marc", 1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(1, null)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Lists tasks with date, status, both filters, or no filters")
    void listsTasksWithOptionalFilters() throws Exception {
        createTask(7);

        mockMvc.perform(get("/api/cleaning-tasks")
                        .headers(headers("alice", 1L))
                        .param("date", "2026-07-14"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        mockMvc.perform(get("/api/cleaning-tasks")
                        .headers(headers("alice", 1L))
                        .param("status", "TODO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        mockMvc.perform(get("/api/cleaning-tasks")
                        .headers(headers("alice", 1L))
                        .param("date", "2026-07-14")
                        .param("status", "TODO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        mockMvc.perform(get("/api/cleaning-tasks").headers(headers("alice", 1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));
    }

    @Test
    @DisplayName("Requires the task to be started before it can be completed")
    void cannotCompleteTodoTask() throws Exception {
        long id = createTask(2);
        mockMvc.perform(patch("/api/cleaning-tasks/{id}/complete", id)
                        .headers(headers("alice", 1L)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("A manager can assign an unstarted task later")
    void assignsTaskAfterPlanning() throws Exception {
        long id = createTask(5);
        mockMvc.perform(patch("/api/cleaning-tasks/{id}/assignment", id)
                        .headers(headers("marc", 1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedTo\":\"bob\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedTo").value("bob"));

        mockMvc.perform(patch("/api/cleaning-tasks/{id}/start", id)
                        .headers(headers("alice", 1L)))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/cleaning-tasks/{id}/assignment", id)
                        .headers(headers("marc", 1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedTo\":\"alice\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Completing a started task updates the room and notifies the PMS")
    void completionUpdatesRoomAndNotifiesPms() throws Exception {
        long id = createTask(3);
        mockMvc.perform(patch("/api/cleaning-tasks/{id}/start", id)
                        .headers(headers("alice", 1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        mockMvc.perform(patch("/api/cleaning-tasks/{id}/complete", id)
                        .headers(headers("alice", 1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"));

        mockMvc.perform(get("/api/rooms/3").headers(headers("alice", 1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastCleanedAt").isNotEmpty());
        verify(pmsClient).notifyRoomCleaned(eq(3L), any(Instant.class));
    }

    @Test
    @DisplayName("A PMS failure rolls back the completion")
    void rollsBackWhenPmsNotificationFails() throws Exception {
        long id = createTask(4);
        mockMvc.perform(patch("/api/cleaning-tasks/{id}/start", id)
                        .headers(headers("alice", 1L)))
                .andExpect(status().isOk());
        doThrow(new IllegalStateException("PMS unavailable"))
                .when(pmsClient).notifyRoomCleaned(anyLong(), any(Instant.class));

        mockMvc.perform(patch("/api/cleaning-tasks/{id}/complete", id)
                        .headers(headers("alice", 1L)))
                .andExpect(status().isBadGateway());

        mockMvc.perform(get("/api/cleaning-tasks")
                        .headers(headers("alice", 1L))
                        .param("status", "IN_PROGRESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("IN_PROGRESS"));
    }

    private long createTask(int roomId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/cleaning-tasks")
                        .headers(headers("marc", 1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(roomId, null)))
                .andExpect(status().isCreated())
                .andReturn();
        var location = result.getResponse().getHeader(HttpHeaders.LOCATION);
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    private String createBody(int roomId, String assignedTo) throws Exception {
        var assignment = assignedTo == null ? "null" : "\"" + assignedTo + "\"";
        return "{\"roomId\":" + roomId + ",\"cleaningDate\":\"2026-07-14\",\"assignedTo\":"
                + assignment + ",\"comment\":\"Check the terrace\"}";
    }

    private HttpHeaders headers(String user, Long establishmentId) {
        var headers = new HttpHeaders();
        headers.setBearerAuth(TestJwtFactory.token(user));
        headers.set(TenantFilter.ESTABLISHMENT_HEADER, establishmentId.toString());
        return headers;
    }
}
