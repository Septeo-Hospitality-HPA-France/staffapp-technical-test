package com.staffapp.housekeeping;

import com.staffapp.housekeeping.tenant.TenantFilter;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Adds to a MockMvc request the two headers every call to the API needs.
 */
public final class ApiRequests {

    private ApiRequests() {
    }

    /**
     * Calls the API as a demo user (alice, bob, marc, claire or nina), in their own establishment.
     */
    public static RequestPostProcessor as(String username) {
        return request -> {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwtFactory.token(username));
            request.addHeader(TenantFilter.ESTABLISHMENT_HEADER, TestJwtFactory.establishmentOf(username));
            return request;
        };
    }
}
