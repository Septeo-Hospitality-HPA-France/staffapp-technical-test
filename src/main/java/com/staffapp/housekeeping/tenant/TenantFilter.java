package com.staffapp.housekeeping.tenant;

import com.staffapp.housekeeping.security.SecurityConfiguration;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/**
 * Reads the establishment selected in the front end from the {@value #ESTABLISHMENT_HEADER} header, checks that the
 * authenticated user belongs to it, and exposes it through {@link CurrentEstablishment} for the rest of the request.
 * <p>
 * Registered as a plain servlet filter, it runs after the Spring Security filter chain: the token is already validated
 * and available in the security context.
 */
@Component
public class TenantFilter extends OncePerRequestFilter {

    public static final String ESTABLISHMENT_HEADER = "X-ESTABLISHMENT-ID";

    private static final String ID_PATTERN = "\\d{1,18}";

    /**
     * Tests the decoded path, the one Spring MVC routes: the raw URI of {@code /%61pi/rooms} does not start with
     * {@code /api/}, yet the request reaches the rooms endpoint.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !UrlPathHelper.defaultInstance.getPathWithinApplication(request).startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var header = request.getHeader(ESTABLISHMENT_HEADER);
        if (header == null || !header.matches(ID_PATTERN)) {
            reject(response, HttpStatus.BAD_REQUEST, "Missing or invalid " + ESTABLISHMENT_HEADER + " header");
            return;
        }
        var establishmentId = Long.valueOf(header);
        // The header only selects the establishment: the token decides which one the user may access
        if (!establishmentId.equals(establishmentOfToken())) {
            reject(response, HttpStatus.FORBIDDEN, "You do not have access to establishment " + establishmentId);
            return;
        }
        CurrentEstablishment.set(establishmentId);
        try {
            chain.doFilter(request, response);
        } finally {
            CurrentEstablishment.clear();
        }
    }

    /**
     * Returns the establishment claim of the token, or {@code null} without token or claim: the request is then
     * rejected.
     */
    private static Long establishmentOfToken() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken authentication) {
            var claim = authentication.getToken().getClaimAsString(SecurityConfiguration.ESTABLISHMENT_CLAIM);
            if (claim != null && claim.matches(ID_PATTERN)) {
                return Long.valueOf(claim);
            }
        }
        return null;
    }

    /**
     * Answers with a problem detail (RFC 9457), like the errors raised by the controllers.
     */
    private static void reject(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"title\":\"%s\",\"status\":%d,\"detail\":\"%s\"}"
                .formatted(status.getReasonPhrase(), status.value(), detail));
    }
}
