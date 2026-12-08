package com.staffapp.housekeeping.tenant;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads the establishment selected in the front end from the {@value #ESTABLISHMENT_HEADER} header and exposes it
 * through {@link CurrentEstablishment} for the rest of the request.
 */
@Component
public class TenantFilter extends OncePerRequestFilter {

    public static final String ESTABLISHMENT_HEADER = "X-ESTABLISHMENT-ID";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var header = request.getHeader(ESTABLISHMENT_HEADER);
        if (header == null || !header.matches("\\d{1,18}")) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.getWriter().write("Missing or invalid " + ESTABLISHMENT_HEADER + " header");
            return;
        }
        var establishmentId = Long.valueOf(header);
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            var claim = jwt.getClaims().get("establishment_id");
            Long tokenEstablishmentId = null;
            if (claim instanceof Number number) {
                tokenEstablishmentId = number.longValue();
            } else if (claim instanceof String value && value.matches("\\d{1,18}")) {
                tokenEstablishmentId = Long.valueOf(value);
            }
            if (!establishmentId.equals(tokenEstablishmentId)) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.getWriter().write("Establishment header does not match the authenticated user");
                return;
            }
        }
        CurrentEstablishment.set(establishmentId);
        try {
            chain.doFilter(request, response);
        } finally {
            CurrentEstablishment.clear();
        }
    }
}
