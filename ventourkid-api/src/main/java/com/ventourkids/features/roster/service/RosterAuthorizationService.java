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
 * Roster access via RBAC permissions (not hardcoded role names).
 *
 * <ul>
 *   <li>{@code ROSTER_VIEW} — may call roster APIs</li>
 *   <li>Staff with booking/op-plan/school manage view — cross-school</li>
 *   <li>Otherwise scoped to the school on the actor's school-representative profile</li>
 * </ul>
 */
@Service
public class RosterAuthorizationService {
    private static final String PERM_ROSTER_VIEW = "ROSTER_VIEW";
    /** Staff who work across schools (Sales, Ops, TM, Admin). */
    private static final Set<String> CROSS_SCHOOL_PERMISSIONS = Set.of(
            "SCHOOL_MANAGE",
            "BOOKING_VIEW",
            "BOOKING_MANAGE",
            "OPERATIONPLAN_VIEW",
            "OPERATIONPLAN_MANAGE",
            "OPERATIONPLAN_APPROVE"
    );

    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;

    public RosterAuthorizationService(SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository) {
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
    }

    /**
     * Checks whether the authenticated account may attempt roster import / roster APIs.
     */
    public boolean canImportRoster(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authorities(authentication).contains(PERM_ROSTER_VIEW);
    }

    /**
     * Checks whether the account may access roster for the specific booking.
     */
    public boolean canImportRosterForBooking(UUID actorAccountId, Set<String> authorities, Booking booking) {
        if (booking == null || authorities == null || authorities.isEmpty()) {
            return false;
        }
        if (!authorities.contains(PERM_ROSTER_VIEW)) {
            return false;
        }
        if (authorities.stream().anyMatch(CROSS_SCHOOL_PERMISSIONS::contains)) {
            return true;
        }
        if (actorAccountId == null) {
            return false;
        }
        return schoolRepresentativeProfileRepository.findByAccountId(actorAccountId)
                .map(profile -> profile.getSchool() != null
                        && profile.getSchool().getId().equals(booking.getSchoolId()))
                .orElse(false);
    }

    private static Set<String> authorities(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }
}
