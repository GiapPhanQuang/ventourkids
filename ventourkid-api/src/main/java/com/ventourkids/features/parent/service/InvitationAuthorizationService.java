package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Enforces the authorization matrix for staff inviting parents and field adults.
 *
 * <p>Authorization matrix (D2):</p>
 * <ul>
 *   <li>ADMIN — always allowed</li>
 *   <li>TOUR_MANAGER — always allowed</li>
 *   <li>TOUR_OPERATOR_STAFF — always allowed</li>
 *   <li>SALES_STAFF — always allowed (unlike roster import)</li>
 *   <li>SCHOOL_REPRESENTATIVE — only for the school that owns the booking</li>
 * </ul>
 */
@Service
public class InvitationAuthorizationService {

    private static final Set<String> UNRESTRICTED_ROLES = Set.of(
            "ROLE_ADMIN",
            "ROLE_TOUR_MANAGER",
            "ROLE_TOUR_OPERATOR_STAFF",
            "ROLE_SALES_STAFF"
    );

    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final JdbcTemplate jdbcTemplate;

    public InvitationAuthorizationService(
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            JdbcTemplate jdbcTemplate) {
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Asserts that the actor may invite parents for the given operation plan.
     * Throws {@link AppException} with {@code PAR_INVITE_FORBIDDEN} (HTTP 403) if not authorized.
     *
     * @param actorAccountId  authenticated account ID
     * @param actorAuthorities Spring Security authority strings for the actor
     * @param operationPlanId  the plan whose roster is being invited
     */
    public void assertCanInvite(UUID actorAccountId, Set<String> actorAuthorities, UUID operationPlanId) {
        if (actorAuthorities == null || actorAuthorities.isEmpty()) {
            throw forbidden();
        }

        // Unrestricted roles — admin / ops / TM / sales
        if (actorAuthorities.stream().anyMatch(UNRESTRICTED_ROLES::contains)) {
            return;
        }

        // School representative — must belong to the same school as the plan
        if (actorAuthorities.contains("ROLE_SCHOOL_REPRESENTATIVE") && actorAccountId != null) {
            UUID schoolIdForActor = schoolRepresentativeProfileRepository
                    .findByAccountId(actorAccountId)
                    .map(p -> p.getSchool().getId())
                    .orElse(null);
            if (schoolIdForActor != null && planBelongsToSchool(operationPlanId, schoolIdForActor)) {
                return;
            }
        }

        throw forbidden();
    }

    /**
     * Checks whether the actor has at least one invite-eligible authority.
     */
    public boolean canInvite(UUID actorAccountId, Set<String> actorAuthorities, UUID operationPlanId) {
        try {
            assertCanInvite(actorAccountId, actorAuthorities, operationPlanId);
            return true;
        } catch (AppException e) {
            return false;
        }
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private boolean planBelongsToSchool(UUID operationPlanId, UUID schoolId) {
        // operation_plans → bookings → schools (via booking_roster_students)
        List<UUID> rows = jdbcTemplate.query("""
                SELECT b.school_id
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                WHERE op.id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getObject("school_id", UUID.class),
                operationPlanId);
        return rows.stream().anyMatch(schoolId::equals);
    }

    private AppException forbidden() {
        return new AppException(
                "PAR_INVITE_FORBIDDEN",
                "You are not authorized to invite parents for this operation plan",
                HttpStatus.FORBIDDEN);
    }
}
