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
        if ("ACTUAL_HEADCOUNT".equals(item.getItemKind())) {
            return summarizeActualHeadcount(item);
        }
        return PlanItemExecutionSummary.notStarted(0);
    }

    @Transactional(readOnly = true)
    public boolean hasRuntimeSessions(UUID planItemId) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM attendance_sessions WHERE operation_plan_item_id = ?
                """, Long.class, planItemId);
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
        if ("ACTUAL_HEADCOUNT".equalsIgnoreCase(itemKind)) {
            return guideActualHeadcountStatus(planItemId, itemVehicleId, myVehicleIds);
        }
        List<UUID> scope = resolveGuideVehicleScope(itemVehicleId, myVehicleIds);
        if (scope.isEmpty()) {
            return "NOT_STARTED";
        }
        if ("ATTENDANCE".equalsIgnoreCase(itemKind)) {
            return guideAttendanceStatus(planItemId, scope);
        }
        return "NOT_STARTED";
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
            return isVehicleInspectionConfirmed(configJson, itemVehicleId) ? "COMPLETED" : "WAITING_TEACHER";
        }
        boolean allConfirmed = scope.stream()
                .allMatch(vehicleId -> isVehicleInspectionConfirmed(configJson, vehicleId));
        return allConfirmed ? "COMPLETED" : "WAITING_TEACHER";
    }

    private String guideActualHeadcountStatus(
            UUID planItemId,
            UUID itemVehicleId,
            List<UUID> myVehicleIds) {
        String configJson;
        try {
            configJson = jdbcTemplate.queryForObject(
                    "SELECT actual_headcount_config::text FROM operation_plan_items WHERE id = ?",
                    String.class,
                    planItemId);
        } catch (Exception ex) {
            return "NOT_STARTED";
        }
        List<UUID> scope = resolveGuideVehicleScope(itemVehicleId, myVehicleIds);
        if (scope.isEmpty()) {
            return isVehicleInspectionConfirmed(configJson, itemVehicleId) ? "COMPLETED" : "NOT_STARTED";
        }
        boolean allConfirmed = scope.stream()
                .allMatch(vehicleId -> isVehicleInspectionConfirmed(configJson, vehicleId));
        return allConfirmed ? "COMPLETED" : "NOT_STARTED";
    }

    private PlanItemExecutionSummary summarizeActualHeadcount(OperationPlanItem item) {
        Long total = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_vehicles
                WHERE operation_plan_id = ?
                """, Long.class, item.getOperationPlanId());
        int totalVehicles = total == null ? 0 : Math.toIntExact(total);
        int completed = confirmationCount(item.getActualHeadcountConfig());
        if (completed <= 0) {
            return PlanItemExecutionSummary.notStarted(totalVehicles);
        }
        String status = totalVehicles > 0 && completed >= totalVehicles ? "COMPLETED" : "PARTIAL";
        return new PlanItemExecutionSummary(
                status, completed, Math.max(totalVehicles, 1), null, null, null, null);
    }

    private int confirmationCount(String configJson) {
        if (!StringUtils.hasText(configJson)) {
            return 0;
        }
        try {
            Map<String, Object> config = objectMapper.readValue(configJson, new TypeReference<>() {});
            Object raw = config.get("confirmations");
            if (raw instanceof Map<?, ?> confirmations) {
                return confirmations.size();
            }
        } catch (Exception ignored) {
            return 0;
        }
        return 0;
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

        // Only the MOST RECENT session per vehicle counts — a vehicle with an old CLOSED session
        // must not read as "COMPLETED" once a newer session for the same item+vehicle has been
        // reopened (e.g. guide correcting/continuing attendance after backing out to the
        // itinerary and back). The previous query counted a vehicle as closed if it EVER had any
        // closed session for this item, regardless of a newer OPEN one existing — the itinerary
        // would then show "hoàn thành" for an item the guide was actively re-marking, while the
        // attendance screen itself correctly showed the new session still OPEN. Reported
        // 2026-08-25; root cause traced together with the mobile fix in
        // OfflineAttendancePage._prepareItineraryLaunch().
        List<Map<String, Object>> latestPerVehicle = jdbcTemplate.queryForList("""
                SELECT DISTINCT ON (s.operation_vehicle_id) s.operation_vehicle_id, s.status
                FROM attendance_sessions s
                WHERE s.operation_plan_item_id = ?
                  AND s.operation_vehicle_id IN (%s)
                ORDER BY s.operation_vehicle_id, s.started_at DESC
                """.formatted(placeholders),
                args.toArray());

        long closedCount = latestPerVehicle.stream()
                .filter(row -> "CLOSED".equals(row.get("status")))
                .count();
        long openCount = latestPerVehicle.stream()
                .filter(row -> "OPEN".equals(row.get("status")))
                .count();

        if (closedCount >= vehicleIds.size()) {
            return "COMPLETED";
        }
        if (openCount > 0 || closedCount > 0) {
            return "IN_PROGRESS";
        }
        return "NOT_STARTED";
    }

    private record SessionAggregate(
            UUID id,
            String status,
            Instant startedAt,
            Instant endedAt,
            UUID vehicleId) {
    }
}
