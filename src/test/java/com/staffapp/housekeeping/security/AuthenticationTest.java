package com.staffapp.housekeeping.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.staffapp.housekeeping.DemoData;
import com.staffapp.housekeeping.IntegrationTest;
import com.staffapp.housekeeping.TestJwtFactory;
import com.staffapp.housekeeping.tenant.TenantFilter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Only the tokens of the identity provider are accepted: signed with its key, and not expired.
 */
@IntegrationTest
class AuthenticationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Rejects a token signed with another key")
    void rejectsATokenSignedWithAnotherKey() throws Exception {
        mockMvc.perform(get("/api/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenSignedWithAnotherKey())
                        .header(TenantFilter.ESTABLISHMENT_HEADER, DemoData.ESTABLISHMENT_A))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Rejects an expired token")
    void rejectsAnExpiredToken() throws Exception {
        mockMvc.perform(get("/api/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwtFactory.expiredToken("alice"))
                        .header(TenantFilter.ESTABLISHMENT_HEADER, DemoData.ESTABLISHMENT_A))
                .andExpect(status().isUnauthorized());
    }

    /**
     * A token of alice, MANAGER, signed with a key the application does not know.
     */
    private static String tokenSignedWithAnotherKey() {
        var key = new SecretKeySpec(
                "another-signing-key-that-nobody-shares-0123456789".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject("alice")
                .issuedAt(now)
                .expiresAt(now.plus(1, ChronoUnit.HOURS))
                .claim(SecurityConfiguration.ESTABLISHMENT_CLAIM, DemoData.ESTABLISHMENT_A)
                .claim(SecurityConfiguration.ROLE_CLAIM, "MANAGER")
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new NimbusJwtEncoder(new ImmutableSecret<>(key))
                .encode(JwtEncoderParameters.from(header, claims))
                .getTokenValue();
    }
}
