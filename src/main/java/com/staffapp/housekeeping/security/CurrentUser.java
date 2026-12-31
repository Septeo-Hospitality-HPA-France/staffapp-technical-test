package com.staffapp.housekeeping.security;

import org.springframework.security.core.Authentication;

/**
 * The authenticated user of the request, as described by their token: their username ({@code sub}) and whether they
 * are a manager.
 */
public record CurrentUser(String username, boolean manager) {

    public static CurrentUser from(Authentication authentication) {
        var manager = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_MANAGER".equals(authority.getAuthority()));
        return new CurrentUser(authentication.getName(), manager);
    }
}
