package com.ventourkids.features.roster.service;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Enforces the roster import authorization matrix before file parsing starts.
 */
@Service
public class RosterAuthorizationService {
    private static final Set<String> IMPORT_AUTHORITIES = Set.of(
            "ROLE_ADMIN",
            "ROLE_SCHOOL_REPRESENTATIVE",
            "ROLE_TOUR_OPERATOR_STAFF",
            "ROLE_TOUR_MANAGER",
            "SCHOOL_MANAGE"
    );

    /**
     * Checks whether the authenticated account may attempt roster import.
     *
     * @param authentication current authentication
     * @return true when the account is authenticated and has an allowed role or permission
     */
    public boolean canImportRoster(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        Set<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        return authorities.stream().anyMatch(IMPORT_AUTHORITIES::contains);
    }
}
