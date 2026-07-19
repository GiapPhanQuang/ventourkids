package com.ventourkids.features.tracking.service;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public record TrackingPrincipal(UUID accountId, String role) {
    private static final Set<String> TRACKING_ROLES = Set.of(
            "ADMIN",
            "PARENT",
            "SCHOOL_REPRESENTATIVE",
            "TOUR_MANAGER",
            "TOUR_OPERATOR_STAFF",
            "TOUR_GUIDE");

    public static Optional<TrackingPrincipal> from(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated() || authentication.getName() == null) {
            return Optional.empty();
        }

        UUID accountId;
        try {
            accountId = UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }

        String role = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(value -> value.startsWith("ROLE_"))
                .map(value -> value.substring(5).toUpperCase(Locale.ROOT))
                .filter(TRACKING_ROLES::contains)
                .findFirst()
                .orElse(null);
        return role == null ? Optional.empty() : Optional.of(new TrackingPrincipal(accountId, role));
    }

    public boolean hasRole(String expected) {
        return expected != null && expected.equalsIgnoreCase(role);
    }
}
