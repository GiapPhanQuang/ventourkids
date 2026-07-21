package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.dto.TrackingOperationSummaryDto;
import com.ventourkids.features.tracking.service.TrackingPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Repository
public class TrackingOperationAccessRepository {
    private static final String ACTIVE_STAFF = """
            EXISTS (
                SELECT 1
                FROM operation_staff_assignments osa
                WHERE osa.operation_plan_id = op.id
                  AND osa.account_id = ?
                  AND osa.status = 'ACTIVE'
                  AND osa.valid_from <= now()
                  AND (osa.valid_until IS NULL OR osa.valid_until > now())
            )
            """;
    private static final String ACTIVE_PARENT = """
            EXISTS (
                SELECT 1
                FROM user_profiles pp
                JOIN parent_links ptl ON ptl.parent_profile_id = pp.id
                WHERE pp.account_id = ?
                  AND pp.role_type = 'PARENT'
                  AND ptl.operation_plan_id = op.id
                  AND ptl.status = 'ACTIVE'
                  AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
            )
            """;
    private static final String SCHOOL_SCOPE = """
            EXISTS (
                SELECT 1
                FROM user_profiles srp
                WHERE srp.account_id = ?
                  AND srp.role_type = 'SCHOOL_REPRESENTATIVE'
                  AND srp.school_id = b.school_id
            )
            """;
    private static final String UNCLAIMED_MANAGER = """
            NOT EXISTS (
                SELECT 1
                FROM operation_staff_assignments manager_assignment
                WHERE manager_assignment.operation_plan_id = op.id
                  AND manager_assignment.duty_role = 'TOUR_MANAGER'
                  AND manager_assignment.status = 'ACTIVE'
                  AND manager_assignment.valid_from <= now()
                  AND (manager_assignment.valid_until IS NULL OR manager_assignment.valid_until > now())
            )
            """;

    private final JdbcTemplate jdbcTemplate;

    public TrackingOperationAccessRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean hasOperationAccess(TrackingPrincipal principal, UUID operationPlanId) {
        if (principal == null || operationPlanId == null || principal.hasRole("ADMIN")) {
            return false;
        }
        String predicate = predicateFor(principal.role());
        if (predicate == null) {
            return false;
        }
        Boolean allowed = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM operation_plans op
                    JOIN bookings b ON b.id = op.booking_id
                    WHERE op.id = ? AND %s
                )
                """.formatted(predicate), Boolean.class, operationPlanId, principal.accountId());
        return Boolean.TRUE.equals(allowed);
    }

    public Page<TrackingOperationSummaryDto> findAccessibleOperations(
            TrackingPrincipal principal,
            String keyword,
            Pageable pageable) {
        if (principal == null || principal.hasRole("ADMIN")) {
            return Page.empty(pageable);
        }
        String predicate = listingPredicateFor(principal.role());
        if (predicate == null) {
            return Page.empty(pageable);
        }
        String normalizedKeyword = keyword == null || keyword.isBlank() ? null : "%" + keyword.trim() + "%";
        String keywordFilter = normalizedKeyword == null
                ? ""
                : " AND (s.name ILIKE ? OR CAST(op.id AS text) ILIKE ? OR CAST(op.booking_id AS text) ILIKE ?)";

        String from = """
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN schools s ON s.id = b.school_id
                WHERE %s%s
                """.formatted(predicate, keywordFilter);
        Object[] baseArgs = normalizedKeyword == null
                ? new Object[]{principal.accountId()}
                : new Object[]{principal.accountId(), normalizedKeyword, normalizedKeyword, normalizedKeyword};

        Long total = jdbcTemplate.queryForObject("SELECT count(*) " + from, Long.class, baseArgs);
        Object[] pageArgs = java.util.Arrays.copyOf(baseArgs, baseArgs.length + 2);
        pageArgs[baseArgs.length] = pageable.getPageSize();
        pageArgs[baseArgs.length + 1] = pageable.getOffset();

        List<TrackingOperationSummaryDto> content = jdbcTemplate.query("""
                SELECT op.id,
                       op.booking_id,
                       op.status,
                       b.desired_tour_date,
                       b.school_id,
                       s.name AS school_name,
                       (SELECT count(*) FROM operation_vehicles ov
                        WHERE ov.operation_plan_id = op.id AND ov.status = 'ACTIVE') AS vehicle_count,
                       (SELECT count(*) FROM tracker_assignments ta
                        WHERE ta.operation_plan_id = op.id AND ta.active) AS tracker_count,
                       %s AS manager_claimable
                %s
                ORDER BY b.desired_tour_date DESC, op.created_at DESC
                LIMIT ? OFFSET ?
                """.formatted(UNCLAIMED_MANAGER, from), (rs, rowNum) -> new TrackingOperationSummaryDto(
                rs.getObject("id", UUID.class),
                rs.getObject("booking_id", UUID.class),
                rs.getString("status"),
                dateValue(rs.getDate("desired_tour_date")),
                rs.getObject("school_id", UUID.class),
                rs.getString("school_name"),
                rs.getLong("vehicle_count"),
                rs.getLong("tracker_count"),
                rs.getBoolean("manager_claimable")), pageArgs);
        return new PageImpl<>(content, pageable, total == null ? 0 : total);
    }

    public Set<UUID> visibleAssignments(TrackingPrincipal principal, UUID operationPlanId) {
        Set<UUID> visible = new LinkedHashSet<>(visibleVehicleAssignments(principal, operationPlanId));
        if (!hasOperationAccess(principal, operationPlanId)
                || principal.hasRole("TOUR_OPERATOR_STAFF")) {
            return visible;
        }
        if (principal.hasRole("PARENT")) {
            visible.addAll(parentSelectedStudentAssignments(principal.accountId(), operationPlanId));
            return visible;
        }
        if (principal.hasRole("TOUR_GUIDE")
                || principal.hasRole("TOUR_MANAGER")
                || principal.hasRole("SCHOOL_REPRESENTATIVE")) {
            visible.addAll(consentedSelectedStudentAssignments(operationPlanId));
        }
        return visible;
    }

    public Set<UUID> visibleVehicleAssignments(TrackingPrincipal principal, UUID operationPlanId) {
        if (!hasOperationAccess(principal, operationPlanId)) {
            return Set.of();
        }
        if (principal.hasRole("PARENT")) {
            return new LinkedHashSet<>(jdbcTemplate.queryForList("""
                    SELECT DISTINCT ta.id
                    FROM tracker_assignments ta
                    JOIN operation_vehicle_rosters ovr
                      ON ovr.operation_vehicle_id = ta.operation_vehicle_id
                     AND ovr.operation_plan_id = ta.operation_plan_id
                     AND ovr.active
                    JOIN parent_links ptl
                      ON ptl.roster_student_id = ovr.roster_student_id
                     AND ptl.operation_plan_id = ta.operation_plan_id
                     AND ptl.status = 'ACTIVE'
                     AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                    JOIN user_profiles pp ON pp.id = ptl.parent_profile_id
                    WHERE pp.account_id = ?
                      AND pp.role_type = 'PARENT'
                      AND ta.operation_plan_id = ?
                      AND ta.target_type = 'VEHICLE'
                      AND ta.active
                    """, UUID.class, principal.accountId(), operationPlanId));
        }
        return new LinkedHashSet<>(jdbcTemplate.queryForList("""
                SELECT ta.id
                FROM tracker_assignments ta
                WHERE ta.operation_plan_id = ?
                  AND ta.target_type IN ('VEHICLE', 'GROUP')
                  AND ta.active
                """, UUID.class, operationPlanId));
    }

    public Set<UUID> visibleOperationVehicleIds(TrackingPrincipal principal, UUID operationPlanId) {
        if (!hasOperationAccess(principal, operationPlanId)) {
            return Set.of();
        }
        if (!principal.hasRole("PARENT")) {
            return new LinkedHashSet<>(jdbcTemplate.queryForList("""
                    SELECT id FROM operation_vehicles
                    WHERE operation_plan_id = ? AND status = 'ACTIVE'
                    """, UUID.class, operationPlanId));
        }
        return new LinkedHashSet<>(jdbcTemplate.queryForList("""
                SELECT DISTINCT ovr.operation_vehicle_id
                FROM operation_vehicle_rosters ovr
                JOIN parent_links ptl
                  ON ptl.roster_student_id = ovr.roster_student_id
                 AND ptl.operation_plan_id = ovr.operation_plan_id
                 AND ptl.status = 'ACTIVE'
                 AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                JOIN user_profiles pp ON pp.id = ptl.parent_profile_id
                WHERE pp.account_id = ?
                  AND pp.role_type = 'PARENT'
                  AND ovr.operation_plan_id = ?
                  AND ovr.active
                """, UUID.class, principal.accountId(), operationPlanId));
    }

    public boolean parentOwnsRosterStudent(UUID accountId, UUID operationPlanId, UUID rosterStudentId) {
        Boolean value = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM user_profiles pp
                    JOIN parent_links ptl ON ptl.parent_profile_id = pp.id
                    WHERE pp.account_id = ?
                      AND pp.role_type = 'PARENT'
                      AND ptl.operation_plan_id = ?
                      AND ptl.roster_student_id = ?
                      AND ptl.status = 'ACTIVE'
                      AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                )
                """, Boolean.class, accountId, operationPlanId, rosterStudentId);
        return Boolean.TRUE.equals(value);
    }

    public boolean hasIndividualTrackerConsent(UUID operationPlanId, UUID rosterStudentId) {
        Boolean value = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM booking_roster_students brs
                    JOIN child_consents cc
                      ON cc.student_id = brs.student_id
                     AND cc.school_id = brs.school_id
                    WHERE brs.id = ?
                      AND brs.operation_plan_id = ?
                      AND brs.roster_status = 'ACTIVE'
                      AND cc.consent_type = 'INDIVIDUAL_TRACKER'
                      AND cc.status = 'GRANTED'
                )
                """, Boolean.class, rosterStudentId, operationPlanId);
        return Boolean.TRUE.equals(value);
    }

    public boolean hasActiveStaffDuty(UUID accountId, UUID operationPlanId, String dutyRole) {
        Boolean value = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM operation_staff_assignments
                    WHERE account_id = ? AND operation_plan_id = ? AND duty_role = ?
                      AND status = 'ACTIVE' AND valid_from <= now()
                      AND (valid_until IS NULL OR valid_until > now())
                )
                """, Boolean.class, accountId, operationPlanId, dutyRole);
        return Boolean.TRUE.equals(value);
    }

    public Set<UUID> activeStaffAccounts(UUID operationPlanId, String dutyRole) {
        return new LinkedHashSet<>(jdbcTemplate.queryForList("""
                SELECT account_id FROM operation_staff_assignments
                WHERE operation_plan_id = ? AND duty_role = ? AND status = 'ACTIVE'
                  AND valid_from <= now() AND (valid_until IS NULL OR valid_until > now())
                """, UUID.class, operationPlanId, dutyRole));
    }

    public Set<UUID> schoolRepresentativeAccounts(UUID operationPlanId) {
        return new LinkedHashSet<>(jdbcTemplate.queryForList("""
                SELECT DISTINCT srp.account_id
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                JOIN user_profiles srp ON srp.school_id = b.school_id
                WHERE op.id = ? AND srp.account_id IS NOT NULL
                  AND srp.role_type = 'SCHOOL_REPRESENTATIVE'
                """, UUID.class, operationPlanId));
    }

    public Set<UUID> parentAccountsForAssignment(UUID operationPlanId, UUID assignmentId) {
        if (assignmentId == null) {
            return Set.of();
        }
        return new LinkedHashSet<>(jdbcTemplate.queryForList("""
                SELECT DISTINCT pp.account_id
                FROM tracker_assignments ta
                JOIN operation_vehicle_rosters ovr
                  ON ovr.operation_vehicle_id = ta.operation_vehicle_id
                 AND ovr.operation_plan_id = ta.operation_plan_id
                 AND ovr.active
                JOIN parent_links ptl
                  ON ptl.operation_plan_id = ta.operation_plan_id
                 AND ptl.roster_student_id = ovr.roster_student_id
                 AND ptl.status = 'ACTIVE'
                 AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                JOIN user_profiles pp ON pp.id = ptl.parent_profile_id
                WHERE ta.id = ? AND ta.operation_plan_id = ?
                  AND pp.role_type = 'PARENT'
                """, UUID.class, assignmentId, operationPlanId));
    }

    private Set<UUID> parentSelectedStudentAssignments(UUID accountId, UUID operationPlanId) {
        return new LinkedHashSet<>(jdbcTemplate.queryForList("""
                SELECT DISTINCT assignment.id
                FROM tracker_assignments assignment
                JOIN booking_roster_students student
                  ON student.id = COALESCE(assignment.roster_student_id, assignment.target_id)
                 AND student.operation_plan_id = assignment.operation_plan_id
                 AND student.roster_status = 'ACTIVE'
                JOIN child_consents consent
                  ON consent.student_id = student.student_id
                 AND consent.school_id = student.school_id
                 AND consent.consent_type = 'INDIVIDUAL_TRACKER'
                 AND consent.status = 'GRANTED'
                JOIN parent_links trip_link
                  ON trip_link.roster_student_id = student.id
                 AND trip_link.operation_plan_id = assignment.operation_plan_id
                 AND trip_link.status = 'ACTIVE'
                 AND (trip_link.expires_at IS NULL OR trip_link.expires_at > now())
                JOIN user_profiles parent ON parent.id = trip_link.parent_profile_id
                WHERE parent.account_id = ?
                  AND parent.role_type = 'PARENT'
                  AND assignment.operation_plan_id = ?
                  AND assignment.target_type = 'SELECTED_STUDENT'
                  AND assignment.active
                  AND assignment.school_confirmed_authorization
                  AND assignment.selected_tracker_reason IS NOT NULL
                """, UUID.class, accountId, operationPlanId));
    }

    private Set<UUID> consentedSelectedStudentAssignments(UUID operationPlanId) {
        return new LinkedHashSet<>(jdbcTemplate.queryForList("""
                SELECT DISTINCT assignment.id
                FROM tracker_assignments assignment
                JOIN booking_roster_students student
                  ON student.id = COALESCE(assignment.roster_student_id, assignment.target_id)
                 AND student.operation_plan_id = assignment.operation_plan_id
                 AND student.roster_status = 'ACTIVE'
                JOIN child_consents consent
                  ON consent.student_id = student.student_id
                 AND consent.school_id = student.school_id
                 AND consent.consent_type = 'INDIVIDUAL_TRACKER'
                 AND consent.status = 'GRANTED'
                WHERE assignment.operation_plan_id = ?
                  AND assignment.target_type = 'SELECTED_STUDENT'
                  AND assignment.active
                  AND assignment.school_confirmed_authorization
                  AND assignment.selected_tracker_reason IS NOT NULL
                """, UUID.class, operationPlanId));
    }

    private String predicateFor(String role) {
        return switch (role) {
            case "PARENT" -> ACTIVE_PARENT;
            case "SCHOOL_REPRESENTATIVE" -> SCHOOL_SCOPE;
            case "TOUR_MANAGER", "TOUR_OPERATOR_STAFF", "TOUR_GUIDE" -> ACTIVE_STAFF;
            default -> null;
        };
    }

    private String listingPredicateFor(String role) {
        if ("TOUR_MANAGER".equals(role)) {
            return "(" + ACTIVE_STAFF + " OR " + UNCLAIMED_MANAGER + ")";
        }
        return predicateFor(role);
    }

    private static java.time.LocalDate dateValue(Date value) {
        return value == null ? null : value.toLocalDate();
    }
}
