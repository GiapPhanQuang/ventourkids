package com.ventourkids.features.notification.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class NotificationRecipientResolver {

    private final JdbcTemplate jdbcTemplate;

    public NotificationRecipientResolver(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Set<UUID> findActiveAccountIdsByRoleTypes(Collection<String> roleTypes) {
        if (roleTypes == null || roleTypes.isEmpty()) {
            return Set.of();
        }
        List<String> roles = roleTypes.stream()
                .filter(role -> role != null && !role.isBlank())
                .distinct()
                .toList();
        if (roles.isEmpty()) {
            return Set.of();
        }
        String placeholders = roles.stream().map(role -> "?").collect(Collectors.joining(", "));
        return jdbcTemplate.query("""
                SELECT DISTINCT up.account_id
                FROM user_profiles up
                JOIN accounts a ON a.id = up.account_id
                WHERE up.role_type IN (%s)
                  AND COALESCE(up.status, 'ACTIVE') = 'ACTIVE'
                  AND COALESCE(a.status, 'ACTIVE') = 'ACTIVE'
                  AND up.account_id IS NOT NULL
                """.formatted(placeholders),
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                roles.toArray()).stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public Set<UUID> findAccountIdsByProfileIds(Collection<UUID> profileIds) {
        if (profileIds == null || profileIds.isEmpty()) {
            return Set.of();
        }
        List<UUID> ids = profileIds.stream().filter(id -> id != null).distinct().toList();
        if (ids.isEmpty()) {
            return Set.of();
        }
        String placeholders = ids.stream().map(id -> "?").collect(Collectors.joining(", "));
        return jdbcTemplate.query("""
                SELECT DISTINCT up.account_id
                FROM user_profiles up
                JOIN accounts a ON a.id = up.account_id
                WHERE up.id IN (%s)
                  AND COALESCE(up.status, 'ACTIVE') = 'ACTIVE'
                  AND COALESCE(a.status, 'ACTIVE') = 'ACTIVE'
                  AND up.account_id IS NOT NULL
                """.formatted(placeholders),
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                ids.toArray()).stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public Set<UUID> findBookingStakeholderAccountIds(UUID bookingId, boolean includeSchoolRep, boolean includeSales) {
        if (bookingId == null) {
            return Set.of();
        }
        String schoolRepSelect = includeSchoolRep ? "school_rep.account_id" : "NULL::uuid";
        String salesSelect = includeSales ? "sales.account_id" : "NULL::uuid";
        return jdbcTemplate.query("""
                SELECT DISTINCT account_id
                FROM (
                    SELECT %s AS account_id
                    FROM bookings b
                    LEFT JOIN user_profiles school_rep ON school_rep.id = b.school_representative_profile_id
                    LEFT JOIN accounts school_rep_account ON school_rep_account.id = school_rep.account_id
                    WHERE b.id = ?
                      AND COALESCE(school_rep.status, 'ACTIVE') = 'ACTIVE'
                      AND COALESCE(school_rep_account.status, 'ACTIVE') = 'ACTIVE'
                    UNION ALL
                    SELECT %s AS account_id
                    FROM bookings b
                    LEFT JOIN user_profiles sales ON sales.id = b.sales_staff_profile_id
                    LEFT JOIN accounts sales_account ON sales_account.id = sales.account_id
                    WHERE b.id = ?
                      AND COALESCE(sales.status, 'ACTIVE') = 'ACTIVE'
                      AND COALESCE(sales_account.status, 'ACTIVE') = 'ACTIVE'
                ) x
                WHERE account_id IS NOT NULL
                """.formatted(schoolRepSelect, salesSelect),
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                bookingId,
                bookingId).stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * Teachers / GVCN on the plan roster (vehicle assignment not required).
     * {@code tourRef} may be an operation-plan id or a booking id.
     */
    public Set<UUID> findAccompanyingTeacherAccountIds(UUID tourRef) {
        if (tourRef == null) {
            return Set.of();
        }
        return jdbcTemplate.query("""
                SELECT DISTINCT accompanying.account_id
                FROM booking_roster_accompanying accompanying
                JOIN accounts a ON a.id = accompanying.account_id
                WHERE accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                  AND accompanying.roster_status = 'ACTIVE'
                  AND accompanying.account_id IS NOT NULL
                  AND COALESCE(a.status, 'ACTIVE') = 'ACTIVE'
                  AND (
                        accompanying.operation_plan_id = ?
                     OR accompanying.operation_plan_id IN (
                            SELECT op.id FROM operation_plans op WHERE op.booking_id = ?
                        )
                      )
                """,
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                tourRef,
                tourRef).stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * School representatives of the school that owns this tour (booking and/or plan).
     */
    public Set<UUID> findSchoolRepresentativeAccountIds(UUID operationPlanId, UUID bookingId) {
        if (operationPlanId == null && bookingId == null) {
            return Set.of();
        }
        return jdbcTemplate.query("""
                SELECT DISTINCT school.account_id
                FROM bookings b
                LEFT JOIN operation_plans op ON op.booking_id = b.id
                JOIN user_profiles designated
                  ON designated.id = b.school_representative_profile_id
                 AND designated.role_type = 'SCHOOL_REP'
                JOIN user_profiles school
                  ON school.role_type = 'SCHOOL_REP'
                 AND school.school_id = COALESCE(b.school_id, designated.school_id)
                JOIN accounts a ON a.id = school.account_id
                WHERE (op.id = ? OR b.id = ?)
                  AND COALESCE(school.status, 'ACTIVE') = 'ACTIVE'
                  AND COALESCE(a.status, 'ACTIVE') = 'ACTIVE'
                  AND school.account_id IS NOT NULL
                """,
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                operationPlanId,
                bookingId != null ? bookingId : operationPlanId).stream()
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * Teachers / GVCN assigned to a vehicle on the plan (for face-enrollment reminders).
     * Does not require FACE_ENROLLMENT_CAPTURE — reminder is informational.
     */
    public Set<UUID> findVehicleTeacherAccountIds(UUID operationPlanId) {
        return findVehicleTeacherAccountIds(operationPlanId, null);
    }

    /**
     * Teachers / GVCN on the plan; when {@code operationVehicleId} is set, only that bus.
     */
    public Set<UUID> findVehicleTeacherAccountIds(UUID operationPlanId, UUID operationVehicleId) {
        if (operationPlanId == null) {
            return Set.of();
        }
        if (operationVehicleId == null) {
            return jdbcTemplate.query("""
                    SELECT DISTINCT accompanying.account_id
                    FROM booking_roster_accompanying accompanying
                    JOIN accounts a ON a.id = accompanying.account_id
                    WHERE accompanying.operation_plan_id = ?
                      AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                      AND accompanying.roster_status = 'ACTIVE'
                      AND accompanying.operation_vehicle_id IS NOT NULL
                      AND accompanying.account_id IS NOT NULL
                      AND COALESCE(a.status, 'ACTIVE') = 'ACTIVE'
                    """,
                    (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                    operationPlanId).stream().collect(Collectors.toCollection(LinkedHashSet::new));
        }
        return jdbcTemplate.query("""
                SELECT DISTINCT accompanying.account_id
                FROM booking_roster_accompanying accompanying
                JOIN accounts a ON a.id = accompanying.account_id
                WHERE accompanying.operation_plan_id = ?
                  AND accompanying.operation_vehicle_id = ?
                  AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                  AND accompanying.roster_status = 'ACTIVE'
                  AND accompanying.account_id IS NOT NULL
                  AND COALESCE(a.status, 'ACTIVE') = 'ACTIVE'
                """,
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                operationPlanId,
                operationVehicleId).stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Tour guides assigned to a vehicle on the plan (user_profiles role_type=TOUR_GUIDE). */
    public Set<UUID> findVehicleGuideAccountIds(UUID operationPlanId) {
        if (operationPlanId == null) {
            return Set.of();
        }
        return jdbcTemplate.query("""
                SELECT DISTINCT up.account_id
                FROM operation_vehicles ov
                JOIN user_profiles up ON up.id = ov.tour_guide_profile_id
                JOIN accounts a ON a.id = up.account_id
                WHERE ov.operation_plan_id = ?
                  AND ov.tour_guide_profile_id IS NOT NULL
                  AND up.account_id IS NOT NULL
                  AND COALESCE(up.status, 'ACTIVE') = 'ACTIVE'
                  AND COALESCE(a.status, 'ACTIVE') = 'ACTIVE'
                """,
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                operationPlanId).stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Parents with an ACTIVE trip link to a roster student (e.g. teacher-authored medical-note updates). */
    public Set<UUID> findActiveParentAccountIdsByRosterStudent(UUID rosterStudentId) {
        if (rosterStudentId == null) {
            return Set.of();
        }
        return jdbcTemplate.query("""
                SELECT DISTINCT COALESCE(ptl.parent_user_id, up.account_id) AS account_id
                FROM parent_links ptl
                LEFT JOIN user_profiles up ON up.id = ptl.parent_profile_id
                JOIN accounts a ON a.id = COALESCE(ptl.parent_user_id, up.account_id)
                WHERE ptl.roster_student_id = ?
                  AND ptl.link_type = 'TRIP'
                  AND ptl.status = 'ACTIVE'
                  AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                  AND COALESCE(a.status, 'ACTIVE') = 'ACTIVE'
                """,
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                rosterStudentId).stream()
                .filter(id -> id != null)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * Sale on booking + lead operator + vehicle teachers for face-enrollment D-N reminders.
     */
    public Set<UUID> findFaceEnrollmentReminderRecipients(
            UUID bookingId,
            UUID leadOperatorStaffProfileId,
            UUID operationPlanId) {
        Set<UUID> recipients = new LinkedHashSet<>();
        recipients.addAll(findBookingStakeholderAccountIds(bookingId, false, true));
        if (leadOperatorStaffProfileId != null) {
            recipients.addAll(findAccountIdsByProfileIds(List.of(leadOperatorStaffProfileId)));
        }
        recipients.addAll(findVehicleTeacherAccountIds(operationPlanId));
        return recipients;
    }

    /** Active account emails for the given account ids (skips blank / inactive). */
    public Set<String> findActiveEmailsByAccountIds(Collection<UUID> accountIds) {
        if (accountIds == null || accountIds.isEmpty()) {
            return Set.of();
        }
        List<UUID> ids = accountIds.stream().filter(id -> id != null).distinct().toList();
        if (ids.isEmpty()) {
            return Set.of();
        }
        String placeholders = ids.stream().map(id -> "?").collect(Collectors.joining(", "));
        return jdbcTemplate.query("""
                SELECT DISTINCT LOWER(TRIM(a.email)) AS email
                FROM accounts a
                WHERE a.id IN (%s)
                  AND COALESCE(a.status, 'ACTIVE') = 'ACTIVE'
                  AND a.email IS NOT NULL
                  AND TRIM(a.email) <> ''
                """.formatted(placeholders),
                (rs, rowNum) -> rs.getString("email"),
                ids.toArray()).stream()
                .filter(email -> email != null && email.contains("@"))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
