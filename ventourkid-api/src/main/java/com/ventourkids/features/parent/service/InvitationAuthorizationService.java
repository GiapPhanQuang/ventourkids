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
 * Parent/field-adult invite access via RBAC permissions (not hardcoded staff role names).
 *
 * <ul>
 *   <li>{@code ROSTER_VIEW} required</li>
 *   <li>Cross-school when actor also has booking / op-plan / school manage permissions</li>
 *   <li>Otherwise scoped to the school on the actor's school-representative profile</li>
 * </ul>
 */
@Service
public class InvitationAuthorizationService {

    private static final String PERM_ROSTER_VIEW = "ROSTER_VIEW";
    private static final Set<String> CROSS_SCHOOL_PERMISSIONS = Set.of(
            "SCHOOL_MANAGE",
            "BOOKING_VIEW",
            "BOOKING_MANAGE",
            "OPERATIONPLAN_VIEW",
            "OPERATIONPLAN_MANAGE",
            "OPERATIONPLAN_APPROVE"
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
     */
    public void assertCanInvite(UUID actorAccountId, Set<String> actorAuthorities, UUID operationPlanId) {
        if (actorAuthorities == null || actorAuthorities.isEmpty()
                || !actorAuthorities.contains(PERM_ROSTER_VIEW)) {
            throw forbidden();
        }

        if (actorAuthorities.stream().anyMatch(CROSS_SCHOOL_PERMISSIONS::contains)) {
            return;
        }

        if (actorAccountId != null) {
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

    private boolean planBelongsToSchool(UUID operationPlanId, UUID schoolId) {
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
