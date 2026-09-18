package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.dto.TrackingContractDto.CheckpointVehicleArrivalView;
import com.ventourkids.features.tracking.dto.TrackingContractDto.CheckpointView;
import com.ventourkids.features.tracking.dto.TrackingContractDto.OperationSummaryView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public class TrackingQueryJdbcRepository {

    private final JdbcTemplate jdbcTemplate;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public TrackingQueryJdbcRepository(JdbcTemplate jdbcTemplate,
                                       NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
    }

    // --- GuideLocationSnapshotService methods ---

    public Optional<String> findGuideFullName(UUID guideProfileId) {
        List<String> rows = jdbcTemplate.query(
                """
                SELECT a.full_name
                FROM user_profiles up
                JOIN accounts a ON a.id = up.account_id
                WHERE up.id = ?
                """,
                (rs, rowNum) -> rs.getString(1),
                guideProfileId);
        return rows.isEmpty() ? Optional.empty() : Optional.ofNullable(rows.get(0));
    }

    public List<TelemetryPositionRow> findLatestTelemetryPositions(UUID operationPlanId, UUID guideProfileId) {
        return jdbcTemplate.query(
                """
                SELECT latitude, longitude, accuracy_meters, battery_level, quality_status, recorded_at
                FROM telemetry_events
                WHERE operation_plan_id = ?
                  AND tour_guide_id = ?
                  AND event_type = 'POSITION'
                  AND latitude IS NOT NULL
                ORDER BY recorded_at DESC
                LIMIT 5
                """,
                (rs, rowNum) -> new TelemetryPositionRow(
                        rs.getBigDecimal("latitude"),
                        rs.getBigDecimal("longitude"),
                        rs.getBigDecimal("accuracy_meters"),
                        rs.getObject("battery_level") != null ? rs.getInt("battery_level") : null,
                        rs.getString("quality_status"),
                        rs.getTimestamp("recorded_at") != null ? rs.getTimestamp("recorded_at").toInstant() : null),
                operationPlanId,
                guideProfileId);
    }

    public List<CheckpointView> findCheckpointsWithProgress(UUID operationPlanId) {
        List<CheckpointView> checkpoints = jdbcTemplate.query(
                """
                SELECT
                    oc.id,
                    oc.sort_order,
                    oc.kind,
                    oc.name,
                    oc.latitude,
                    oc.longitude,
                    oc.planned_start
                FROM operation_checkpoints oc
                WHERE oc.operation_plan_id = ?
                ORDER BY oc.sort_order ASC NULLS LAST, oc.created_at ASC
                """,
                (rs, rowNum) -> CheckpointView.builder()
                        .id(rs.getObject("id", UUID.class))
                        .sortOrder(rs.getObject("sort_order") != null ? rs.getInt("sort_order") : null)
                        .kind(rs.getString("kind"))
                        .name(rs.getString("name"))
                        .latitude(rs.getObject("latitude") != null ? rs.getDouble("latitude") : null)
                        .longitude(rs.getObject("longitude") != null ? rs.getDouble("longitude") : null)
                        .plannedStart(rs.getTimestamp("planned_start") != null
                                ? rs.getTimestamp("planned_start").toInstant() : null)
                        .vehicleArrivals(List.of())
                        .build(),
                operationPlanId);

        Map<UUID, List<CheckpointVehicleArrivalView>> arrivalsByCheckpoint = new HashMap<>();
        for (CheckpointVehicleProgressRow row : findVehicleCheckpointProgress(operationPlanId)) {
            String status = row.completedAt() != null
                    ? "COMPLETED"
                    : row.arrivedAt() != null ? "ARRIVED" : null;
            if (status == null) {
                continue;
            }
            arrivalsByCheckpoint
                    .computeIfAbsent(row.checkpointId(), key -> new ArrayList<>())
                    .add(CheckpointVehicleArrivalView.builder()
                            .operationVehicleId(row.operationVehicleId())
                            .vehicleLabel(row.vehicleLabel())
                            .arrivedAt(row.arrivedAt())
                            .completedAt(row.completedAt())
                            .source(row.arrivalSource())
                            .progressStatus(status)
                            .build());
        }

        for (CheckpointView checkpoint : checkpoints) {
            List<CheckpointVehicleArrivalView> arrivals =
                    arrivalsByCheckpoint.getOrDefault(checkpoint.getId(), List.of());
            checkpoint.setVehicleArrivals(arrivals);
            Instant earliestArrival = null;
            Instant earliestCompleted = null;
            boolean anyCompleted = false;
            boolean anyArrived = false;
            for (CheckpointVehicleArrivalView arrival : arrivals) {
                if ("COMPLETED".equalsIgnoreCase(arrival.getProgressStatus())) {
                    anyCompleted = true;
                }
                if (arrival.getArrivedAt() != null) {
                    anyArrived = true;
                    if (earliestArrival == null || arrival.getArrivedAt().isBefore(earliestArrival)) {
                        earliestArrival = arrival.getArrivedAt();
                    }
                }
                if (arrival.getCompletedAt() != null
                        && (earliestCompleted == null || arrival.getCompletedAt().isBefore(earliestCompleted))) {
                    earliestCompleted = arrival.getCompletedAt();
                }
            }
            if (anyCompleted) {
                checkpoint.setProgressStatus("COMPLETED");
            } else if (anyArrived) {
                checkpoint.setProgressStatus("ARRIVED");
            }
            checkpoint.setArrivedAt(earliestArrival);
            checkpoint.setCompletedAt(earliestCompleted);
        }
        return checkpoints;
    }

    private List<CheckpointVehicleProgressRow> findVehicleCheckpointProgress(UUID operationPlanId) {
        return jdbcTemplate.query(
                """
                SELECT
                    e.checkpoint_id,
                    vj.operation_vehicle_id,
                    COALESCE(NULLIF(v.plate_number, ''), NULLIF(v.external_label, ''), NULLIF(v.vehicle_type, ''), 'Xe')
                        AS vehicle_label,
                    MIN(e.occurred_at) FILTER (WHERE e.event_type = 'ARRIVAL') AS arrived_at,
                    MIN(e.occurred_at) FILTER (WHERE e.event_type = 'DEPARTURE') AS completed_at,
                    MAX(e.source) FILTER (WHERE e.event_type = 'ARRIVAL') AS arrival_source
                FROM operation_checkpoint_events e
                JOIN vehicle_journeys vj ON vj.id = e.journey_id
                JOIN operation_vehicles v ON v.id = vj.operation_vehicle_id
                WHERE vj.operation_plan_id = ?
                  AND COALESCE(vj.status, '') <> 'CANCELLED'
                  AND e.event_type IN ('ARRIVAL', 'DEPARTURE')
                GROUP BY e.checkpoint_id, vj.operation_vehicle_id, v.plate_number, v.external_label, v.vehicle_type
                """,
                (rs, rowNum) -> new CheckpointVehicleProgressRow(
                        rs.getObject("checkpoint_id", UUID.class),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label"),
                        rs.getTimestamp("arrived_at") != null ? rs.getTimestamp("arrived_at").toInstant() : null,
                        rs.getTimestamp("completed_at") != null ? rs.getTimestamp("completed_at").toInstant() : null,
                        rs.getString("arrival_source")),
                operationPlanId);
    }

    public Set<UUID> findParentVisibleVehicleIds(UUID operationPlanId, UUID accountId) {
        return findViewerVisibleVehicleIds(operationPlanId, accountId);
    }

    /**
     * Vehicles a parent or teacher may watch: child's assigned bus, accompanying
     * adult assignment, or an active field grant with a vehicle.
     */
    public Set<UUID> findViewerVisibleVehicleIds(UUID operationPlanId, UUID accountId) {
        List<UUID> ids = jdbcTemplate.query(
                """
                SELECT DISTINCT vehicle_id
                FROM (
                    SELECT ovr.operation_vehicle_id AS vehicle_id
                    FROM operation_vehicle_rosters ovr
                    JOIN booking_roster_students brs ON brs.id = ovr.roster_student_id
                    JOIN parent_links pl ON (
                        (
                            pl.link_type = 'TRIP'
                            AND pl.roster_student_id = brs.id
                            AND pl.operation_plan_id = ovr.operation_plan_id
                        )
                        OR (
                            pl.link_type = 'CHILD'
                            AND (
                                pl.roster_student_id = brs.id
                                OR (pl.student_id IS NOT NULL AND pl.student_id = brs.student_id)
                            )
                        )
                    )
                    LEFT JOIN user_profiles pp ON pp.id = pl.parent_profile_id
                    WHERE ovr.operation_plan_id = ?
                      AND ovr.active = true
                      AND (pp.account_id = ? OR pl.parent_user_id = ?)
                      AND COALESCE(pl.status, 'ACTIVE') IN ('ACTIVE', 'VERIFIED')
                      AND COALESCE(pl.link_status, 'ACTIVE') = 'ACTIVE'
                      AND pl.revoked_at IS NULL
                      AND (pl.expires_at IS NULL OR pl.expires_at > now())

                    UNION

                    SELECT accompanying.operation_vehicle_id AS vehicle_id
                    FROM booking_roster_accompanying accompanying
                    WHERE accompanying.operation_plan_id = ?
                      AND accompanying.account_id = ?
                      AND accompanying.operation_vehicle_id IS NOT NULL
                      AND accompanying.roster_status = 'ACTIVE'
                      AND accompanying.participant_role IN (
                          'TEACHER', 'HOMEROOM_TEACHER', 'ACCOMPANYING_PARENT')

                    UNION

                    SELECT tfg.operation_vehicle_id AS vehicle_id
                    FROM trip_field_grants tfg
                    WHERE tfg.operation_plan_id = ?
                      AND tfg.account_id = ?
                      AND tfg.operation_vehicle_id IS NOT NULL
                      AND tfg.status = 'ACTIVE'
                      AND tfg.participant_role IN (
                          'TEACHER', 'HOMEROOM_TEACHER', 'ACCOMPANYING_PARENT')
                      AND (tfg.expires_at IS NULL OR tfg.expires_at > now())
                ) scoped
                """,
                (rs, rowNum) -> rs.getObject(1, UUID.class),
                operationPlanId,
                accountId,
                accountId,
                operationPlanId,
                accountId,
                operationPlanId,
                accountId);
        return new HashSet<>(ids);
    }

    // --- CheckpointProgressService methods ---

    public int countVehicleOnPlan(UUID vehicleId, UUID planId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_vehicles
                WHERE id = ? AND operation_plan_id = ?
                """, Integer.class, vehicleId, planId);
        return count == null ? 0 : count;
    }

    public List<CheckpointProgressRow> findCheckpointsByPlan(UUID tourId) {
        return jdbcTemplate.query("""
                SELECT oc.id, oc.sort_order, oc.kind, oc.name, dest.id AS destination_id
                FROM operation_checkpoints oc
                LEFT JOIN activity_templates act ON act.id = oc.activity_id
                LEFT JOIN destinations dest ON dest.id = act.destination_id
                WHERE oc.operation_plan_id = ?
                ORDER BY oc.sort_order ASC, oc.name ASC
                """,
                (rs, rowNum) -> new CheckpointProgressRow(
                        rs.getObject("id", UUID.class),
                        rs.getInt("sort_order"),
                        rs.getString("kind"),
                        rs.getString("name"),
                        rs.getObject("destination_id", UUID.class)),
                tourId);
    }

    public Optional<CheckpointGeoRow> findCheckpointGeo(UUID planId, UUID checkpointId) {
        List<CheckpointGeoRow> rows = jdbcTemplate.query("""
                SELECT id, name, latitude, longitude
                FROM operation_checkpoints
                WHERE operation_plan_id = ? AND id = ?
                """,
                (rs, rowNum) -> new CheckpointGeoRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("name"),
                        rs.getObject("latitude") != null ? rs.getDouble("latitude") : null,
                        rs.getObject("longitude") != null ? rs.getDouble("longitude") : null),
                planId,
                checkpointId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public Optional<CheckpointProgressRow> findCheckpointByIdAndPlan(UUID checkpointId, UUID tourId) {
        List<CheckpointProgressRow> rows = jdbcTemplate.query("""
                SELECT id, sort_order, kind, name
                FROM operation_checkpoints
                WHERE id = ? AND operation_plan_id = ?
                """,
                (rs, rowNum) -> new CheckpointProgressRow(
                        rs.getObject("id", UUID.class),
                        rs.getInt("sort_order"),
                        rs.getString("kind"),
                        rs.getString("name"),
                        null),
                checkpointId,
                tourId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public List<Map<String, Object>> findRequiredAttendancePlanItems(UUID tourId, UUID checkpointId, UUID vehicleId) {
        return jdbcTemplate.queryForList("""
                SELECT i.id, i.title
                FROM operation_plan_items i
                WHERE i.operation_plan_id = ?
                  AND i.anchor_checkpoint_id = ?
                  AND i.item_kind = 'ATTENDANCE'
                  AND i.required = true
                  AND (i.operation_vehicle_id IS NULL OR i.operation_vehicle_id = ?)
                ORDER BY i.sort_order
                """, tourId, checkpointId, vehicleId);
    }

    // --- TrackingOperationQueryService methods ---

    public enum AccessScope {
        PARENT,
        SCHOOL,
        TEACHER,
        TOUR_GUIDE,
        TOUR_MANAGER,
        TOUR_OPERATOR_ASSIGNED,
        STAFF_ALL
    }

    public record AccessibleOperationsPage(
            List<OperationSummaryView> content,
            long totalElements
    ) {
    }

    public AccessibleOperationsPage findAccessibleOperationsPage(
            AccessScope scope,
            UUID accountId,
            String keyword,
            int limit,
            int offset) {
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("accountId", accountId)
                .addValue("keyword", normalizedKeyword)
                .addValue("limit", limit)
                .addValue("offset", offset);

        String fromAndWhere = buildFromAndWhere(scope);
        long totalElements = countAccessibleOperations(fromAndWhere, params);

        String fullSql = """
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
                """;

        List<OperationSummaryView> content =
                findAccessibleOperations(fullSql, params, normalizedKeyword);
        return new AccessibleOperationsPage(content, totalElements);
    }

    private String buildFromAndWhere(AccessScope scope) {
        String keywordPredicate = """
                AND (
                    CAST(:keyword AS text) = ''
                    OR CAST(op.id AS text) ILIKE CONCAT('%', CAST(:keyword AS text), '%')
                    OR COALESCE(sch.name, '') ILIKE CONCAT('%', CAST(:keyword AS text), '%')
                    OR COALESCE(tp.name, '') ILIKE CONCAT('%', CAST(:keyword AS text), '%')
                )
                """;
        return """
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN schools sch ON sch.id = b.school_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE op.status NOT IN ('CANCELLED')
                """ + accessPredicate(scope) + keywordPredicate;
    }

    public String accessPredicate(AccessScope scope) {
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

    public long countAccessibleOperations(String fromAndWhere, MapSqlParameterSource params) {
        Long total = namedParameterJdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT op.id) " + fromAndWhere,
                params,
                Long.class);
        return total == null ? 0L : total;
    }

    public List<OperationSummaryView> findAccessibleOperations(
            String sql, MapSqlParameterSource params, String keyword) {
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword;
        return namedParameterJdbcTemplate.query(sql, params,
                (rs, rowNum) -> {
                    Date tourDate = rs.getDate("tour_date");
                    return OperationSummaryView.builder()
                            .operationPlanId(rs.getObject("operation_plan_id", UUID.class))
                            .status(rs.getString("status"))
                            .schoolName(rs.getString("school_name"))
                            .tourName(rs.getString("tour_name"))
                            .tourDate(tourDate == null ? null : tourDate.toLocalDate())
                            .managerClaimable(rs.getBoolean("manager_claimable"))
                            .keyword(kw)
                            .build();
                });
    }

    public record TelemetryPositionRow(
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal accuracyMeters,
            Integer batteryLevel,
            String qualityStatus,
            java.time.Instant recordedAt) {
    }

    public record CheckpointProgressRow(UUID id, int sortOrder, String kind, String name, UUID destinationId) {
    }

    public record CheckpointGeoRow(UUID id, String name, Double latitude, Double longitude) {
    }

    public record CheckpointVehicleProgressRow(
            UUID checkpointId,
            UUID operationVehicleId,
            String vehicleLabel,
            Instant arrivedAt,
            Instant completedAt,
            String arrivalSource) {
    }
}
