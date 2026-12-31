package com.staffapp.housekeeping.tenant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.staffapp.housekeeping.DemoData;
import com.staffapp.housekeeping.IntegrationTest;
import com.staffapp.housekeeping.TestJwtFactory;
import java.net.URI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The establishment header only selects the establishment to work on: the token decides which one the user may access.
 */
@IntegrationTest
class TenantFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Rejects a request without establishment header")
    void rejectsARequestWithoutEstablishmentHeader() throws Exception {
        mockMvc.perform(get("/api/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwtFactory.token("alice")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Rejects a malformed establishment header")
    void rejectsAMalformedEstablishmentHeader() throws Exception {
        mockMvc.perform(get("/api/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwtFactory.token("alice"))
                        .header(TenantFilter.ESTABLISHMENT_HEADER, "1 OR 1=1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Rejects an employee who asks for another establishment")
    void rejectsAnEmployeeWhoAsksForAnotherEstablishment() throws Exception {
        mockMvc.perform(get("/api/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwtFactory.token("alice"))
                        .header(TenantFilter.ESTABLISHMENT_HEADER, DemoData.ESTABLISHMENT_B))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("You do not have access to establishment 2"));
    }

    @Test
    @DisplayName("Rejects a manager who asks for another establishment")
    void rejectsAManagerWhoAsksForAnotherEstablishment() throws Exception {
        mockMvc.perform(get("/api/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwtFactory.token("nina"))
                        .header(TenantFilter.ESTABLISHMENT_HEADER, DemoData.ESTABLISHMENT_A))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Checks an encoded path too: /%61pi/rooms is routed to /api/rooms")
    void checksAnEncodedPathToo() throws Exception {
        mockMvc.perform(get(URI.create("/%61pi/rooms"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwtFactory.token("alice"))
                        .header(TenantFilter.ESTABLISHMENT_HEADER, DemoData.ESTABLISHMENT_B))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Rejects a token without establishment")
    void rejectsATokenWithoutEstablishment() throws Exception {
        mockMvc.perform(get("/api/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwtFactory.token("alice", null, "STAFF"))
                        .header(TenantFilter.ESTABLISHMENT_HEADER, DemoData.ESTABLISHMENT_A))
                .andExpect(status().isForbidden());
    }
}
