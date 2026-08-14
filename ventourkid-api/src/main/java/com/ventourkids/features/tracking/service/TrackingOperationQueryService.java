package com.ventourkids.features.tracking.service;

import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.tracking.dto.TrackingContractDto.OperationSummaryView;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.sql.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Lists operation plans visible on the tracking dashboard, scoped by caller role
 * against the unified schema ({@code user_profiles}, {@code parent_links},
 * {@code operation_plans.staff} jsonb, {@code operation_vehicles.tour_guide_profile_id}).
 */
@Service
@RequiredArgsConstructor
public class TrackingOperationQueryService {

    private static final Set<String> STAFF_ROLES = Set.of(
            AccountRole.ADMIN.name(),
            AccountRole.SALES_STAFF.name(),
            AccountRole.TOUR_OPERATOR_STAFF.name(),
            AccountRole.TOUR_MANAGER.name(),
            AccountRole.TOUR_GUIDE.name()
    );

    private final NamedParameterJdbcTemplate jdbc;

    @Transactional(readOnly = true)
    public Map<String, Object> listAccessibleOperations(
            Authentication authentication,
            String keyword,
            int page,
            int size) {
        UUID accountId = UUID.fromString(authentication.getName());
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(code -> code.startsWith("ROLE_") ? code.substring(5) : code)
                .collect(Collectors.toSet());

        int pageSize = Math.max(1, Math.min(size, 100));
        int pageNumber = Math.max(0, page);
        int offset = pageNumber * pageSize;
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : "";

        Scope scope = resolveScope(roles);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("accountId", accountId)
                .addValue("keyword", normalizedKeyword)
                .addValue("limit", pageSize)
                .addValue("offset", offset);

        String accessPredicate = accessPredicate(scope);
        String keywordPredicate = """
                AND (
                    CAST(:keyword AS text) = ''
                    OR CAST(op.id AS text) ILIKE CONCAT('%', CAST(:keyword AS text), '%')
                    OR COALESCE(sch.name, '') ILIKE CONCAT('%', CAST(:keyword AS text), '%')
                    OR COALESCE(tp.name, '') ILIKE CONCAT('%', CAST(:keyword AS text), '%')
                )
                """;

        String fromAndWhere = """
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN schools sch ON sch.id = b.school_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE op.status NOT IN ('CANCELLED')
                """ + accessPredicate + keywordPredicate;

        Long total = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT op.id) " + fromAndWhere,
                params,
                Long.class);
        long totalElements = total == null ? 0L : total;

        List<OperationSummaryView> content = jdbc.query("""
                SELECT
                    operation_plan_id,
                    status,
                    school_name,
                    tour_name,
                    tour_date,
                    manager_claimable
                FROM (
                    SELECT DISTINCT ON (op.id)
                        op.id AS operation_plan_id,
                        op.status,
                        sch.name AS school_name,
                        COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                        COALESCE(b.desired_tour_date, op.planned_date) AS tour_date,
                        (
                            NOT EXISTS (
                                SELECT 1
                                FROM jsonb_array_elements(COALESCE(op.staff, '[]'::jsonb)) staff_entry
                                WHERE upper(COALESCE(staff_entry->>'role', '')) LIKE '%TOUR_MANAGER%'
                                  AND COALESCE((staff_entry->>'active')::boolean, true)
                            )
                            AND op.lead_operator_staff_profile_id IS NULL
                        ) AS manager_claimable,
                        op.updated_at
                    """ + fromAndWhere + """
                    ORDER BY op.id, COALESCE(b.desired_tour_date, op.planned_date) DESC NULLS LAST, op.updated_at DESC
                ) scoped
                ORDER BY tour_date DESC NULLS LAST, updated_at DESC
                LIMIT :limit OFFSET :offset
                """,
                params,
                (rs, rowNum) -> {
                    Date tourDate = rs.getDate("tour_date");
                    return OperationSummaryView.builder()
                            .operationPlanId(rs.getObject("operation_plan_id", UUID.class))
                            .status(rs.getString("status"))
                            .schoolName(rs.getString("school_name"))
                            .tourName(rs.getString("tour_name"))
                            .tourDate(tourDate == null ? null : tourDate.toLocalDate())
                            .managerClaimable(rs.getBoolean("manager_claimable"))
                            .keyword(normalizedKeyword.isBlank() ? null : normalizedKeyword)
                            .build();
                });

        int totalPages = pageSize == 0 ? 0 : (int) Math.ceil((double) totalElements / pageSize);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("content", content);
        payload.put("number", pageNumber);
        payload.put("size", pageSize);
        payload.put("totalElements", totalElements);
        payload.put("totalPages", totalPages);
        return payload;
    }

    private enum Scope {
        PARENT,
        SCHOOL,
        TEACHER,
        TOUR_GUIDE,
        TOUR_MANAGER,
        TOUR_OPERATOR_ASSIGNED,
        STAFF_ALL
    }

    private Scope resolveScope(Set<String> roles) {
        // An accompanying parent keeps the PARENT role even though they may
        // receive field capabilities for one operation.  Never let an
        // additional role on that account broaden the parent tracking list.
        if (roles.contains(AccountRole.PARENT.name())) {
            return Scope.PARENT;
        }
        if (roles.contains(AccountRole.ADMIN.name()) || roles.contains(AccountRole.SALES_STAFF.name())) {
            return Scope.STAFF_ALL;
        }
        if (roles.contains(AccountRole.TOUR_OPERATOR_STAFF.name())) {
            return Scope.TOUR_OPERATOR_ASSIGNED;
        }
        if (roles.contains(AccountRole.TOUR_MANAGER.name())) {
            return Scope.TOUR_MANAGER;
        }
        if (roles.contains(AccountRole.TOUR_GUIDE.name())) {
            return Scope.TOUR_GUIDE;
        }
        if (roles.contains(AccountRole.TEACHER.name())) {
            return Scope.TEACHER;
        }
        if (roles.contains(AccountRole.SCHOOL_REPRESENTATIVE.name())) {
            return Scope.SCHOOL;
        }
        if (roles.stream().noneMatch(STAFF_ROLES::contains)) {
            return Scope.PARENT;
        }
        return Scope.STAFF_ALL;
    }

    private String accessPredicate(Scope scope) {
        return switch (scope) {
            case PARENT -> """
                    AND (
                        EXISTS (
                            SELECT 1
                            FROM parent_links ptl
                            JOIN user_profiles pp
                              ON pp.id = ptl.parent_profile_id
                             AND pp.role_type = 'PARENT'
                            WHERE pp.account_id = :accountId
                              AND ptl.operation_plan_id = op.id
                              AND ptl.link_type = 'TRIP'
                              AND ptl.roster_student_id IS NOT NULL
                              AND ptl.status = 'ACTIVE'
                              AND (ptl.expires_at IS NULL OR ptl.expires_at > now())
                        )
                        OR EXISTS (
                            SELECT 1
                            FROM trip_field_grants field_grant
                            WHERE field_grant.account_id = :accountId
                              AND field_grant.operation_plan_id = op.id
                              AND field_grant.participant_role = 'ACCOMPANYING_PARENT'
                              AND field_grant.status = 'ACTIVE'
                              AND field_grant.starts_at <= now()
                              AND field_grant.expires_at > now()
                        )
                        OR EXISTS (
                            SELECT 1
                            FROM booking_roster_accompanying accompanying
                            WHERE accompanying.operation_plan_id = op.id
                              AND accompanying.account_id = :accountId
                              AND accompanying.participant_role = 'ACCOMPANYING_PARENT'
                              AND accompanying.roster_status = 'ACTIVE'
                        )
                    )
                    AND op.status NOT IN ('COMPLETED')
                    """;
            case SCHOOL -> """
                    AND EXISTS (
                        SELECT 1
                        FROM user_profiles actor_srp
                        WHERE actor_srp.account_id = :accountId
                          AND actor_srp.role_type = 'SCHOOL_REP'
                          AND actor_srp.school_id = COALESCE(
                              b.school_id,
                              (
                                  SELECT booking_srp.school_id
                                  FROM user_profiles booking_srp
                                  WHERE booking_srp.id = b.school_representative_profile_id
                                    AND booking_srp.role_type = 'SCHOOL_REP'
                                  LIMIT 1
                              )
                          )
                    )
                    AND op.status IN ('APPROVED', 'READY', 'IN_PROGRESS', 'COMPLETED')
                    """;
            case TEACHER -> """
                    AND (
                        EXISTS (
                            SELECT 1
                            FROM booking_roster_accompanying accompanying
                            WHERE accompanying.operation_plan_id = op.id
                              AND accompanying.account_id = :accountId
                              AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                              AND accompanying.roster_status = 'ACTIVE'
                        )
                        OR EXISTS (
                            SELECT 1
                            FROM trip_field_grants tfg
                            WHERE tfg.operation_plan_id = op.id
                              AND tfg.account_id = :accountId
                              AND tfg.status = 'ACTIVE'
                              AND tfg.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                              AND (tfg.expires_at IS NULL OR tfg.expires_at > now())
                        )
                    )
                    AND op.status NOT IN ('COMPLETED', 'CANCELLED')
                    """;
            case TOUR_GUIDE -> """
                    AND (
                        EXISTS (
                            SELECT 1
                            FROM user_profiles guide
                            JOIN operation_vehicles ov ON ov.tour_guide_profile_id = guide.id
                            WHERE guide.account_id = :accountId
                              AND guide.role_type = 'TOUR_GUIDE'
                              AND ov.operation_plan_id = op.id
                        )
                        OR EXISTS (
                            SELECT 1
                            FROM jsonb_array_elements(COALESCE(op.staff, '[]'::jsonb)) staff_entry
                            WHERE (staff_entry->>'accountId')::uuid = :accountId
                              AND COALESCE((staff_entry->>'active')::boolean, true)
                        )
                    )
                    """;
            case TOUR_MANAGER -> """
                    AND (
                        EXISTS (
                            SELECT 1
                            FROM jsonb_array_elements(COALESCE(op.staff, '[]'::jsonb)) staff_entry
                            WHERE (staff_entry->>'accountId')::uuid = :accountId
                              AND COALESCE((staff_entry->>'active')::boolean, true)
                        )
                        OR EXISTS (
                            SELECT 1
                            FROM user_profiles mgr
                            WHERE mgr.account_id = :accountId
                              AND mgr.role_type = 'TOUR_MANAGER'
                              AND mgr.id = op.lead_operator_staff_profile_id
                        )
                        OR (
                            op.status IN ('READY', 'IN_PROGRESS', 'APPROVED')
                            AND NOT EXISTS (
                                SELECT 1
                                FROM jsonb_array_elements(COALESCE(op.staff, '[]'::jsonb)) staff_entry
                                WHERE upper(COALESCE(staff_entry->>'role', '')) LIKE '%TOUR_MANAGER%'
                                  AND COALESCE((staff_entry->>'active')::boolean, true)
                            )
                            AND op.lead_operator_staff_profile_id IS NULL
                        )
                    )
                    """;
            case TOUR_OPERATOR_ASSIGNED -> """
                    AND EXISTS (
                        SELECT 1
                        FROM user_profiles operator_profile
                        WHERE operator_profile.id = op.lead_operator_staff_profile_id
                          AND operator_profile.account_id = :accountId
                          AND operator_profile.role_type = 'TOUR_OPERATOR_STAFF'
                    )
                    """;
            case STAFF_ALL -> "";
        };
    }
}
