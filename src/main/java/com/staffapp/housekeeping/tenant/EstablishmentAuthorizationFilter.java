package com.staffapp.housekeeping.tenant;

import com.staffapp.housekeeping.security.SecurityConfiguration;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/** Validates the requested establishment against the already authenticated JWT. */
public final class EstablishmentAuthorizationFilter extends OncePerRequestFilter {

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().substring(request.getContextPath().length()).startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var headers = request.getHeaders(TenantFilter.ESTABLISHMENT_HEADER);
        var header = headers.hasMoreElements() ? headers.nextElement() : null;
        if (header == null || !header.matches("\\d{1,18}") || headers.hasMoreElements()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.getWriter().write("Missing or invalid " + TenantFilter.ESTABLISHMENT_HEADER + " header");
            return;
        }

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        Object claim = jwt.getToken().getClaim(SecurityConfiguration.ESTABLISHMENT_CLAIM);
        // Only integral numeric claims are accepted; never truncate a fractional claim.
        if (!(claim instanceof Number) || !claim.toString().matches("\\d{1,18}")
                || !Long.valueOf(header).equals(Long.valueOf(claim.toString()))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        chain.doFilter(request, response);
    }
}
