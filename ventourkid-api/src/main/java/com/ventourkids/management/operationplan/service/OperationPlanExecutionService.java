package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.dto.PlanItemExecutionSummary;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class OperationPlanExecutionService {
    private final JdbcTemplate jdbcTemplate;

    public OperationPlanExecutionService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public PlanItemExecutionSummary summarize(OperationPlanItem item) {
        return "ATTENDANCE".equals(item.getItemKind())
                ? summarizeAttendance(item)
                : summarizeLivestream(item);
    }

    @Transactional(readOnly = true)
    public boolean hasRuntimeSessions(UUID planItemId) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT
                    (SELECT count(*) FROM attendance_sessions WHERE operation_plan_item_id = ?)
                  + (SELECT count(*) FROM livestream_sessions WHERE operation_plan_item_id = ?)
                """, Long.class, planItemId, planItemId);
        return count != null && count > 0;
    }

    @Transactional(readOnly = true)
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

    public static String scheduleWarning(Instant plannedStart, Instant plannedEnd, Instant actual) {
        if (actual == null) {
            return null;
        }
        if (plannedStart != null && actual.isBefore(plannedStart)) {
            return "EARLY";
        }
        if (plannedEnd != null && actual.isAfter(plannedEnd)) {
            return "LATE";
        }
        return null;
    }

    private PlanItemExecutionSummary summarizeAttendance(OperationPlanItem item) {
        Long total = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_vehicles v
                WHERE v.operation_plan_id = ?
                  AND EXISTS (
                      SELECT 1 FROM operation_vehicle_rosters vr
                      WHERE vr.operation_vehicle_id = v.id AND vr.active = true
                  )
                """, Long.class, item.getOperationPlanId());
        int totalVehicles = total == null ? 0 : Math.toIntExact(total);
        List<SessionAggregate> sessions = jdbcTemplate.query("""
                SELECT id, status, started_at, closed_at, operation_vehicle_id
                FROM attendance_sessions
                WHERE operation_plan_item_id = ?
                ORDER BY started_at DESC
                """, (rs, rowNum) -> new SessionAggregate(
                rs.getObject("id", UUID.class),
                rs.getString("status"),
                toInstant(rs.getTimestamp("started_at")),
                toInstant(rs.getTimestamp("closed_at")),
                rs.getObject("operation_vehicle_id", UUID.class)), item.getId());
        if (sessions.isEmpty()) {
            return PlanItemExecutionSummary.notStarted(totalVehicles);
        }
        int completed = (int) sessions.stream()
                .filter(s -> "CLOSED".equals(s.status()))
                .map(SessionAggregate::vehicleId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .count();
        boolean anyOpen = sessions.stream().anyMatch(s -> "OPEN".equals(s.status()));
        String status = completed >= totalVehicles && totalVehicles > 0
                ? "COMPLETED"
                : completed > 0 ? "PARTIAL" : anyOpen ? "IN_PROGRESS" : "FAILED";
        SessionAggregate latest = sessions.get(0);
        return new PlanItemExecutionSummary(
                status, completed, totalVehicles, latest.id(),
                latest.startedAt(), latest.endedAt(),
                scheduleWarning(item.getPlannedStart(), item.getPlannedEnd(), latest.startedAt()));
    }

    private PlanItemExecutionSummary summarizeLivestream(OperationPlanItem item) {
        List<SessionAggregate> sessions = jdbcTemplate.query("""
                SELECT id, status, started_at, ended_at, operation_vehicle_id
                FROM livestream_sessions
                WHERE operation_plan_item_id = ?
                ORDER BY started_at DESC NULLS LAST, created_at DESC
                """, (rs, rowNum) -> new SessionAggregate(
                rs.getObject("id", UUID.class),
                rs.getString("status"),
                toInstant(rs.getTimestamp("started_at")),
                toInstant(rs.getTimestamp("ended_at")),
                rs.getObject("operation_vehicle_id", UUID.class)), item.getId());
        if (sessions.isEmpty()) {
            return PlanItemExecutionSummary.notStarted(item.getOperationVehicleId() == null ? 0 : 1);
        }
        SessionAggregate latest = sessions.get(0);
        String status = switch (latest.status()) {
            case "LIVE", "PENDING" -> "IN_PROGRESS";
            case "ENDED" -> "COMPLETED";
            default -> "FAILED";
        };
        return new PlanItemExecutionSummary(
                status, "COMPLETED".equals(status) ? 1 : 0, 1, latest.id(),
                latest.startedAt(), latest.endedAt(),
                scheduleWarning(item.getPlannedStart(), item.getPlannedEnd(), latest.startedAt()));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private record SessionAggregate(
            UUID id,
            String status,
            Instant startedAt,
            Instant endedAt,
            UUID vehicleId) {
    }
}
