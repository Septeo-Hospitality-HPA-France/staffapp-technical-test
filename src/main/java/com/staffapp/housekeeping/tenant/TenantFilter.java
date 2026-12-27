package com.staffapp.housekeeping.tenant;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads the establishment validated and authorized by Spring Security from the
 * {@value #ESTABLISHMENT_HEADER} header and exposes it through {@link CurrentEstablishment}
 * for the rest of the request.
 */
public class TenantFilter extends OncePerRequestFilter {

    public static final String ESTABLISHMENT_HEADER = "X-ESTABLISHMENT-ID";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().substring(request.getContextPath().length()).startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var header = request.getHeader(ESTABLISHMENT_HEADER);
        CurrentEstablishment.set(Long.valueOf(header));
        try {
            chain.doFilter(request, response);
        } finally {
            CurrentEstablishment.clear();
        }
    }
}
