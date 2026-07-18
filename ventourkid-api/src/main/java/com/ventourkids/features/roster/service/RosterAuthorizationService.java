package com.ventourkids.features.roster.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Enforces the roster import authorization matrix before file parsing starts.
 */
@Service
public class RosterAuthorizationService {
    private static final String ROLE_ADMIN = "ROLE_ADMIN";
    private static final String ROLE_SCHOOL_REPRESENTATIVE = "ROLE_SCHOOL_REPRESENTATIVE";
    private static final Set<String> IMPORT_AUTHORITIES = Set.of(
            ROLE_ADMIN,
            ROLE_SCHOOL_REPRESENTATIVE,
            "ROLE_TOUR_OPERATOR_STAFF",
            "ROLE_TOUR_MANAGER",
            "SCHOOL_MANAGE"
    );
    private static final Set<String> CROSS_SCHOOL_AUTHORITIES = Set.of(
            ROLE_ADMIN,
            "ROLE_TOUR_OPERATOR_STAFF",
            "ROLE_TOUR_MANAGER",
            "SCHOOL_MANAGE"
    );

    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;

    public RosterAuthorizationService(SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository) {
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
    }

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

    /**
     * Checks whether the account may import for the specific booking.
     *
     * @param actorAccountId authenticated account id
     * @param authorities authenticated authorities
     * @param booking booking being imported into
     * @return true when the account can import for this booking
     */
    public boolean canImportRosterForBooking(UUID actorAccountId, Set<String> authorities, Booking booking) {
        if (booking == null || authorities == null || authorities.isEmpty()) {
            return false;
        }
        if (authorities.stream().anyMatch(CROSS_SCHOOL_AUTHORITIES::contains)) {
            return true;
        }
        if (!authorities.contains(ROLE_SCHOOL_REPRESENTATIVE) || actorAccountId == null) {
            return false;
        }
        return schoolRepresentativeProfileRepository.findByAccountId(actorAccountId)
                .map(profile -> profile.getSchool().getId().equals(booking.getSchoolId()))
                .orElse(false);
    }
}
