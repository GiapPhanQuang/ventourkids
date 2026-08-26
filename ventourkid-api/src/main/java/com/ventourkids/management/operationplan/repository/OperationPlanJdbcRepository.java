package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Repository
public class OperationPlanJdbcRepository {

    private static final Set<OperationPlanStatus> OPEN_STATUSES = EnumSet.of(
            OperationPlanStatus.PENDING_PLANNING,
            OperationPlanStatus.PLANNING,
            OperationPlanStatus.IN_REVIEW,
            OperationPlanStatus.APPROVED,
            OperationPlanStatus.READY,
            OperationPlanStatus.IN_PROGRESS);

    private final JdbcTemplate jdbcTemplate;

    public OperationPlanJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // --- OperationPlanExecutionService methods ---

    public boolean hasRuntimeSessions(UUID planItemId) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM attendance_sessions WHERE operation_plan_item_id = ?
                """, Long.class, planItemId);
        return count != null && count > 0;
    }

    public List<UUID> findIncompleteRequiredAttendanceItems(UUID planId) {
        return jdbcTemplate.query("""
                SELECT i.id
                FROM operation_plan_items i
                WHERE i.operation_plan_id = ?
                  AND i.item_kind = 'ATTENDANCE'
                  AND i.required = true
                  AND EXISTS (
                      SELECT 1
                      FROM operation_vehicles v
                      WHERE v.operation_plan_id = i.operation_plan_id
                        AND EXISTS (
                            SELECT 1 FROM operation_vehicle_rosters vr
                            WHERE vr.operation_vehicle_id = v.id AND vr.active = true
                        )
                        AND NOT EXISTS (
                            SELECT 1 FROM attendance_sessions s
                            WHERE s.operation_plan_item_id = i.id
                              AND s.operation_vehicle_id = v.id
                              AND s.status = 'CLOSED'
                        )
                  )
                ORDER BY i.sort_order
                """, (rs, rowNum) -> rs.getObject(1, UUID.class), planId);
    }

    public long countVehiclesWithActiveRosters(UUID operationPlanId) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_vehicles v
                WHERE v.operation_plan_id = ?
                  AND EXISTS (
                      SELECT 1 FROM operation_vehicle_rosters vr
                      WHERE vr.operation_vehicle_id = v.id AND vr.active = true
                  )
                """, Long.class, operationPlanId);
        return count == null ? 0L : count;
    }

    public List<SessionRow> findAttendanceSessionsByPlanItem(UUID planItemId) {
        return jdbcTemplate.query("""
                SELECT id, status, started_at, closed_at, operation_vehicle_id
                FROM attendance_sessions
                WHERE operation_plan_item_id = ?
                ORDER BY started_at DESC
                """, (rs, rowNum) -> new SessionRow(
                rs.getObject("id", UUID.class),
                rs.getString("status"),
                toInstant(rs.getTimestamp("started_at")),
                toInstant(rs.getTimestamp("closed_at")),
                rs.getObject("operation_vehicle_id", UUID.class)), planItemId);
    }

    public long countVehiclesForPlan(UUID operationPlanId) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_vehicles
                WHERE operation_plan_id = ?
                """, Long.class, operationPlanId);
        return count == null ? 0L : count;
    }

    public String findVehicleInspectionConfig(UUID planItemId) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT vehicle_inspection_config::text FROM operation_plan_items WHERE id = ?",
                    String.class,
                    planItemId);
        } catch (Exception ex) {
            return null;
        }
    }

    public String findActualHeadcountConfig(UUID planItemId) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT actual_headcount_config::text FROM operation_plan_items WHERE id = ?",
                    String.class,
                    planItemId);
        } catch (Exception ex) {
            return null;
        }
    }

    public List<Map<String, Object>> findLatestAttendanceStatusPerVehicle(UUID planItemId, List<UUID> vehicleIds) {
        String placeholders = vehicleIds.stream().map(id -> "?").collect(Collectors.joining(", "));
        List<Object> args = new ArrayList<>();
        args.add(planItemId);
        args.addAll(vehicleIds);
        return jdbcTemplate.queryForList("""
                SELECT DISTINCT ON (s.operation_vehicle_id) s.operation_vehicle_id, s.status
                FROM attendance_sessions s
                WHERE s.operation_plan_item_id = ?
                  AND s.operation_vehicle_id IN (%s)
                ORDER BY s.operation_vehicle_id, s.started_at DESC
                """.formatted(placeholders),
                args.toArray());
    }

    // --- TourGuideAvailabilityService methods ---

    public List<ConflictRow> findGuideConflicts(UUID candidatePlanId, List<UUID> guideIds) {
        if (guideIds.isEmpty()) {
            return List.of();
        }
        String placeholders = guideIds.stream().map(id -> "?").collect(Collectors.joining(","));
        List<Object> args = new ArrayList<>();
        args.add(candidatePlanId);
        args.addAll(guideIds);
        args.add(candidatePlanId);
        args.addAll(guideIds);

        String sql = """
                SELECT guide_id, plan_id, status, planned_date, window_start, window_end, source
                FROM (
                  SELECT ov.tour_guide_profile_id AS guide_id,
                         op.id AS plan_id,
                         op.status AS status,
                         op.planned_date AS planned_date,
                         (SELECT oc.planned_start FROM operation_checkpoints oc
                           WHERE oc.operation_plan_id = op.id
                             AND upper(oc.kind) = 'PICKUP'
                             AND oc.planned_start IS NOT NULL
                           ORDER BY oc.sort_order ASC
                           LIMIT 1) AS window_start,
                         (SELECT oc.planned_start FROM operation_checkpoints oc
                           WHERE oc.operation_plan_id = op.id
                             AND upper(oc.kind) = 'DROPOFF'
                             AND oc.planned_start IS NOT NULL
                           ORDER BY oc.sort_order DESC
                           LIMIT 1) AS window_end,
                         'VEHICLE_PRIMARY' AS source
                    FROM operation_vehicles ov
                    JOIN operation_plans op ON op.id = ov.operation_plan_id
                   WHERE op.id <> ?
                     AND ov.tour_guide_profile_id IN (%s)
                     AND op.status IN (%s)
                  UNION
                  SELECT bra.user_profile_id AS guide_id,
                         op.id AS plan_id,
                         op.status AS status,
                         op.planned_date AS planned_date,
                         (SELECT oc.planned_start FROM operation_checkpoints oc
                           WHERE oc.operation_plan_id = op.id
                             AND upper(oc.kind) = 'PICKUP'
                             AND oc.planned_start IS NOT NULL
                           ORDER BY oc.sort_order ASC
                           LIMIT 1) AS window_start,
                         (SELECT oc.planned_start FROM operation_checkpoints oc
                           WHERE oc.operation_plan_id = op.id
                             AND upper(oc.kind) = 'DROPOFF'
                             AND oc.planned_start IS NOT NULL
                           ORDER BY oc.sort_order DESC
                           LIMIT 1) AS window_end,
                         'ACCOMPANYING' AS source
                    FROM booking_roster_accompanying bra
                    JOIN operation_plans op ON op.id = bra.operation_plan_id
                   WHERE op.id <> ?
                     AND bra.user_profile_id IN (%s)
                     AND bra.participant_role = 'TOUR_GUIDE'
                     AND bra.roster_status = 'ACTIVE'
                     AND op.status IN (%s)
                ) conflicts
                ORDER BY guide_id, planned_date NULLS LAST, plan_id
                """.formatted(placeholders, statusInClause(), placeholders, statusInClause());

        List<ConflictRow> rawRows = jdbcTemplate.query(sql, (rs, rowNum) -> {
            UUID guideId = rs.getObject("guide_id", UUID.class);
            UUID planId = rs.getObject("plan_id", UUID.class);
            if (guideId == null || planId == null) {
                return null;
            }
            OperationPlanStatus status;
            try {
                status = OperationPlanStatus.valueOf(rs.getString("status"));
            } catch (Exception ex) {
                return null;
            }
            if (!OPEN_STATUSES.contains(status)) {
                return null;
            }
            LocalDate plannedDate = rs.getDate("planned_date") == null
                    ? null
                    : rs.getDate("planned_date").toLocalDate();
            return new ConflictRow(
                    guideId,
                    planId,
                    status,
                    plannedDate,
                    toInstant(rs.getTimestamp("window_start")),
                    toInstant(rs.getTimestamp("window_end")),
                    rs.getString("source"));
        }, args.toArray());

        return rawRows.stream().filter(Objects::nonNull).collect(Collectors.toList());
    }

    private static String statusInClause() {
        return OPEN_STATUSES.stream()
                .map(status -> "'" + status.name() + "'")
                .collect(Collectors.joining(", "));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    public record SessionRow(UUID id, String status, Instant startedAt, Instant endedAt, UUID vehicleId) {
    }

    public record ConflictRow(
            UUID guideId,
            UUID planId,
            OperationPlanStatus status,
            LocalDate plannedDate,
            Instant windowStart,
            Instant windowEnd,
            String source) {
    }
}
