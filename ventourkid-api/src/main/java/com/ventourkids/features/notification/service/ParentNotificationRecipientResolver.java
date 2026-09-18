package com.ventourkids.features.notification.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Resolves parent account IDs for in-app safety/activity notifications.
 */
@Component
public class ParentNotificationRecipientResolver {

    private final JdbcTemplate jdbcTemplate;

    public ParentNotificationRecipientResolver(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UUID> findParentAccountIdsForTour(UUID operationPlanId) {
        return findParentAccountIdsForTour(operationPlanId, false);
    }

    /**
     * Includes EXPIRED trip links — used after tour COMPLETED for retention reminders.
     */
    public List<UUID> findParentAccountIdsForTourIncludingExpired(UUID operationPlanId) {
        return findParentAccountIdsForTour(operationPlanId, true);
    }

    private List<UUID> findParentAccountIdsForTour(UUID operationPlanId, boolean includeExpired) {
        if (operationPlanId == null) {
            return List.of();
        }
        String statusClause = includeExpired
                ? "pl.status IN ('ACTIVE', 'EXPIRED')"
                : "pl.status = 'ACTIVE'";
        String expiryClause = includeExpired
                ? ""
                : " AND (pl.expires_at IS NULL OR pl.expires_at > now())";
        return jdbcTemplate.query("""
                SELECT DISTINCT COALESCE(pl.parent_user_id, up.account_id) AS account_id
                FROM parent_links pl
                LEFT JOIN user_profiles up ON up.id = pl.parent_profile_id
                    AND up.role_type = 'PARENT'
                WHERE pl.operation_plan_id = ?
                  AND %s
                  AND pl.link_type = 'TRIP'
                  %s
                  AND COALESCE(pl.parent_user_id, up.account_id) IS NOT NULL
                """.formatted(statusClause, expiryClause),
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                operationPlanId);
    }

    /**
     * Parents linked to the given roster students only (TRIP on that roster row, or CHILD
     * of the same student). Never falls back to every parent on the tour.
     *
     * {@code tourRef} may be an operation-plan id or a booking id.
     */
    public List<UUID> findParentAccountIdsForRosterStudents(
            UUID tourRef,
            Collection<UUID> rosterStudentIds) {
        if (tourRef == null || rosterStudentIds == null || rosterStudentIds.isEmpty()) {
            return List.of();
        }
        Set<UUID> uniqueStudentIds = rosterStudentIds.stream()
                .filter(id -> id != null)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (uniqueStudentIds.isEmpty()) {
            return List.of();
        }
        String studentPlaceholders = uniqueStudentIds.stream().map(id -> "?").collect(Collectors.joining(", "));
        Object[] params = new Object[uniqueStudentIds.size() + 2];
        int index = 0;
        for (UUID studentId : uniqueStudentIds) {
            params[index++] = studentId;
        }
        params[index++] = tourRef;
        params[index] = tourRef;
        return jdbcTemplate.query("""
                SELECT DISTINCT COALESCE(pl.parent_user_id, up.account_id) AS account_id
                FROM booking_roster_students brs
                JOIN parent_links pl
                    ON (
                        (pl.link_type = 'TRIP' AND pl.roster_student_id = brs.id)
                        OR (pl.link_type = 'CHILD'
                            AND (pl.roster_student_id = brs.id
                                 OR (pl.student_id IS NOT NULL AND pl.student_id = brs.student_id)))
                       )
                   AND COALESCE(pl.status, 'ACTIVE') IN ('ACTIVE', 'VERIFIED')
                   AND COALESCE(pl.link_status, 'ACTIVE') = 'ACTIVE'
                   AND pl.revoked_at IS NULL
                   AND (pl.expires_at IS NULL OR pl.expires_at > now())
                LEFT JOIN user_profiles up
                    ON up.id = pl.parent_profile_id
                   AND up.role_type = 'PARENT'
                WHERE brs.id IN (%s)
                  AND (
                        brs.operation_plan_id = ?
                     OR brs.operation_plan_id IN (
                            SELECT op.id FROM operation_plans op WHERE op.booking_id = ?
                        )
                      )
                  AND COALESCE(pl.parent_user_id, up.account_id) IS NOT NULL
                """.formatted(studentPlaceholders),
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                params);
    }
}
