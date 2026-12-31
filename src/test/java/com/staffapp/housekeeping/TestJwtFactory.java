package com.staffapp.housekeeping;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.staffapp.housekeeping.security.SecurityConfiguration;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Generates signed tokens for the demo users, as the identity provider would in production.
 * <p>
 * Run {@link #main} to print a token per user, for manual calls with curl or an HTTP client.
 */
public final class TestJwtFactory {

    // Must match app.security.jwt.secret in application-test.yml and application-dev.yml
    private static final String SECRET = "dev-only-signing-key-for-the-technical-test-0123456789";

    private static final Map<String, DemoUser> USERS = Map.of(
            "alice", new DemoUser(DemoData.ESTABLISHMENT_A, "STAFF"),
            "bob", new DemoUser(DemoData.ESTABLISHMENT_A, "STAFF"),
            "marc", new DemoUser(DemoData.ESTABLISHMENT_A, "MANAGER"),
            "claire", new DemoUser(DemoData.ESTABLISHMENT_B, "STAFF"),
            "nina", new DemoUser(DemoData.ESTABLISHMENT_B, "MANAGER"));

    private static final NimbusJwtEncoder ENCODER = new NimbusJwtEncoder(
            new ImmutableSecret<>(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));

    private TestJwtFactory() {
    }

    /**
     * Returns a token valid for one hour for a demo user: alice, bob, marc, claire or nina.
     */
    public static String token(String username) {
        var user = user(username);
        return token(username, user.establishmentId(), user.role());
    }

    /**
     * Returns the establishment of a demo user.
     */
    public static Long establishmentOf(String username) {
        return user(username).establishmentId();
    }

    /**
     * Returns a token valid for one hour with the given claims, to test tokens that do not match a demo user. A
     * {@code null} establishment or role leaves the claim out.
     */
    public static String token(String subject, Long establishmentId, String role) {
        return token(subject, establishmentId, role, Instant.now());
    }

    /**
     * Returns a token of a demo user that expired an hour ago.
     */
    public static String expiredToken(String username) {
        var user = user(username);
        return token(username, user.establishmentId(), user.role(), Instant.now().minus(2, ChronoUnit.HOURS));
    }

    /**
     * Returns a token issued at the given time, valid for one hour.
     */
    private static String token(String subject, Long establishmentId, String role, Instant issuedAt) {
        var claims = JwtClaimsSet.builder()
                .subject(subject)
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(1, ChronoUnit.HOURS));
        if (establishmentId != null) {
            claims.claim(SecurityConfiguration.ESTABLISHMENT_CLAIM, establishmentId);
        }
        if (role != null) {
            claims.claim(SecurityConfiguration.ROLE_CLAIM, role);
        }
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return ENCODER.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    private static DemoUser user(String username) {
        var user = USERS.get(username);
        if (user == null) {
            throw new IllegalArgumentException("Unknown demo user: " + username);
        }
        return user;
    }

    public static void main(String[] args) {
        USERS.keySet().stream().sorted().forEach(username -> System.out.println(username + ": " + token(username)));
    }

    private record DemoUser(Long establishmentId, String role) {
    }
}
