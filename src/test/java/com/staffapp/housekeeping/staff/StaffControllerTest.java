package com.staffapp.housekeeping.staff;

import static com.staffapp.housekeeping.ApiRequests.as;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.staffapp.housekeeping.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class StaffControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Lists the employees of the current campsite, ordered by first name")
    void listsTheEmployeesOfTheCurrentCampsite() throws Exception {
        mockMvc.perform(get("/api/staff").with(as("marc")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].firstName").value("Alice"))
                .andExpect(jsonPath("$[0].role").value("STAFF"))
                .andExpect(jsonPath("$[1].firstName").value("Bob"))
                .andExpect(jsonPath("$[2].firstName").value("Marc"))
                .andExpect(jsonPath("$[2].role").value("MANAGER"));
    }

    @Test
    @DisplayName("Never lists the employees of another campsite")
    void neverListsTheEmployeesOfAnotherCampsite() throws Exception {
        mockMvc.perform(get("/api/staff").with(as("nina")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].firstName", containsInAnyOrder("Claire", "Nina")));
    }

    @Test
    @DisplayName("Does not expose the usernames, which are the logins")
    void doesNotExposeTheUsernames() throws Exception {
        mockMvc.perform(get("/api/staff").with(as("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username").doesNotExist());
    }
}
