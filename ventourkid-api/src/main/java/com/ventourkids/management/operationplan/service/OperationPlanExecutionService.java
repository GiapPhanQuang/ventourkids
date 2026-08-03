package com.ventourkids.management.operationplan.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.management.operationplan.dto.PlanItemExecutionSummary;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OperationPlanExecutionService {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public OperationPlanExecutionService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public PlanItemExecutionSummary summarize(OperationPlanItem item) {
        if ("ATTENDANCE".equals(item.getItemKind())) {
            return summarizeAttendance(item);
        }
        if ("VEHICLE_INSPECTION".equals(item.getItemKind())) {
            if (isVehicleInspectionConfirmed(item.getVehicleInspectionConfig(), item.getOperationVehicleId())) {
                return new PlanItemExecutionSummary(
                        "COMPLETED", 1, 1, null, null, null, null);
            }
            return PlanItemExecutionSummary.notStarted(0);
        }
        return summarizeLivestream(item);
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

    @Transactional(readOnly = true)
    public String guideExecutionStatus(
            String itemKind,
            UUID planItemId,
            UUID itemVehicleId,
            List<UUID> myVehicleIds) {
        if ("VEHICLE_INSPECTION".equalsIgnoreCase(itemKind)) {
            return guideVehicleInspectionStatus(planItemId, itemVehicleId, myVehicleIds);
        }
        List<UUID> scope = resolveGuideVehicleScope(itemVehicleId, myVehicleIds);
        if (scope.isEmpty()) {
            return "NOT_STARTED";
        }
        if ("ATTENDANCE".equalsIgnoreCase(itemKind)) {
            return guideAttendanceStatus(planItemId, scope);
        }
        return guideLivestreamStatus(planItemId, scope);
    }

    private String guideVehicleInspectionStatus(
            UUID planItemId,
            UUID itemVehicleId,
            List<UUID> myVehicleIds) {
        String configJson;
        try {
            configJson = jdbcTemplate.queryForObject(
                    "SELECT vehicle_inspection_config::text FROM operation_plan_items WHERE id = ?",
                    String.class,
                    planItemId);
        } catch (Exception ex) {
            return "WAITING_TEACHER";
        }
        List<UUID> scope = resolveGuideVehicleScope(itemVehicleId, myVehicleIds);
        if (scope.isEmpty()) {
            // Teacher-facing / no vehicle scope: any confirmation completes the item.
            return isVehicleInspectionConfirmed(configJson, itemVehicleId) ? "COMPLETED" : "WAITING_TEACHER";
        }
        boolean allConfirmed = scope.stream()
                .allMatch(vehicleId -> isVehicleInspectionConfirmed(configJson, vehicleId));
        return allConfirmed ? "COMPLETED" : "WAITING_TEACHER";
    }

    private boolean isVehicleInspectionConfirmed(String configJson, UUID operationVehicleId) {
        if (!StringUtils.hasText(configJson)) {
            return false;
        }
        try {
            Map<String, Object> config = objectMapper.readValue(configJson, new TypeReference<>() {});
            Object raw = config.get("confirmations");
            if (!(raw instanceof Map<?, ?> confirmations) || confirmations.isEmpty()) {
                return false;
            }
            if (confirmations.containsKey("ALL")) {
                return true;
            }
            if (operationVehicleId != null && confirmations.containsKey(operationVehicleId.toString())) {
                return true;
            }
            return operationVehicleId == null && !confirmations.isEmpty();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static List<UUID> resolveGuideVehicleScope(UUID itemVehicleId, List<UUID> myVehicleIds) {
        if (myVehicleIds == null || myVehicleIds.isEmpty()) {
            return List.of();
        }
        if (itemVehicleId != null) {
            return myVehicleIds.contains(itemVehicleId) ? List.of(itemVehicleId) : List.of();
        }
        return myVehicleIds;
    }

    private String guideAttendanceStatus(UUID planItemId, List<UUID> vehicleIds) {
        String placeholders = vehicleIds.stream().map(id -> "?").collect(java.util.stream.Collectors.joining(", "));
        List<Object> args = new ArrayList<>();
        args.add(planItemId);
        args.addAll(vehicleIds);

        Integer closed = jdbcTemplate.queryForObject("""
                SELECT count(DISTINCT s.operation_vehicle_id)
                FROM attendance_sessions s
                WHERE s.operation_plan_item_id = ?
                  AND s.operation_vehicle_id IN (%s)
                  AND s.status = 'CLOSED'
                """.formatted(placeholders),
                Integer.class,
                args.toArray());
        Integer open = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM attendance_sessions s
                WHERE s.operation_plan_item_id = ?
                  AND s.operation_vehicle_id IN (%s)
                  AND s.status = 'OPEN'
                """.formatted(placeholders),
                Integer.class,
                args.toArray());

        int closedCount = closed == null ? 0 : closed;
        int openCount = open == null ? 0 : open;
        if (closedCount >= vehicleIds.size()) {
            return "COMPLETED";
        }
        if (openCount > 0 || closedCount > 0) {
            return "IN_PROGRESS";
        }
        return "NOT_STARTED";
    }

    private String guideLivestreamStatus(UUID planItemId, List<UUID> vehicleIds) {
        String placeholders = vehicleIds.stream().map(id -> "?").collect(java.util.stream.Collectors.joining(", "));
        List<Object> args = new ArrayList<>();
        args.add(planItemId);
        args.addAll(vehicleIds);

        List<String> statuses = jdbcTemplate.query("""
                SELECT s.status
                FROM livestream_sessions s
                WHERE s.operation_plan_item_id = ?
                  AND s.operation_vehicle_id IN (%s)
                ORDER BY s.started_at DESC NULLS LAST, s.created_at DESC
                LIMIT 1
                """.formatted(placeholders),
                (rs, rowNum) -> rs.getString("status"),
                args.toArray());
        if (statuses.isEmpty()) {
            return "NOT_STARTED";
        }
        return switch (statuses.get(0).toUpperCase(java.util.Locale.ROOT)) {
            case "ENDED" -> "COMPLETED";
            case "LIVE", "PENDING" -> "IN_PROGRESS";
            default -> "FAILED";
        };
    }

    private record SessionAggregate(
            UUID id,
            String status,
            Instant startedAt,
            Instant endedAt,
            UUID vehicleId) {
    }
}
