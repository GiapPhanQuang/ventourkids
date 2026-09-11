package com.ventourkids.management.operationplan.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.management.operationplan.dto.PlanItemExecutionSummary;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.repository.OperationPlanJdbcRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanJdbcRepository.SessionRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OperationPlanExecutionService {
    private final OperationPlanJdbcRepository planJdbcRepository;
    private final ObjectMapper objectMapper;

    public OperationPlanExecutionService(OperationPlanJdbcRepository planJdbcRepository, ObjectMapper objectMapper) {
        this.planJdbcRepository = planJdbcRepository;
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
            if (isVehicleInspectionFailed(item.getVehicleInspectionConfig(), item.getOperationVehicleId())) {
                return new PlanItemExecutionSummary(
                        "FAILED", 0, 1, null, null, null, null);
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
        return planJdbcRepository.hasRuntimeSessions(planItemId);
    }

    @Transactional(readOnly = true)
    public List<UUID> findIncompleteRequiredAttendanceItems(UUID planId) {
        return planJdbcRepository.findIncompleteRequiredAttendanceItems(planId);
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
        long total = planJdbcRepository.countVehiclesWithActiveRosters(item.getOperationPlanId());
        int totalVehicles = Math.toIntExact(total);
        List<SessionRow> sessions = planJdbcRepository.findAttendanceSessionsByPlanItem(item.getId());
        if (sessions.isEmpty()) {
            return PlanItemExecutionSummary.notStarted(totalVehicles);
        }
        int completed = (int) sessions.stream()
                .filter(s -> "CLOSED".equals(s.status()))
                .map(SessionRow::vehicleId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .count();
        boolean anyOpen = sessions.stream().anyMatch(s -> "OPEN".equals(s.status()));
        String status = completed >= totalVehicles && totalVehicles > 0
                ? "COMPLETED"
                : completed > 0 ? "PARTIAL" : anyOpen ? "IN_PROGRESS" : "FAILED";
        SessionRow latest = sessions.get(0);
        return new PlanItemExecutionSummary(
                status, completed, totalVehicles, latest.id(),
                latest.startedAt(), latest.endedAt(),
                scheduleWarning(item.getPlannedStart(), item.getPlannedEnd(), latest.startedAt()));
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
        String configJson = planJdbcRepository.findVehicleInspectionConfig(planItemId);
        if (configJson == null) {
            return "WAITING_TEACHER";
        }
        List<UUID> scope = resolveGuideVehicleScope(itemVehicleId, myVehicleIds);
        if (scope.isEmpty()) {
            if (isVehicleInspectionConfirmed(configJson, itemVehicleId)) {
                return "COMPLETED";
            }
            return isVehicleInspectionFailed(configJson, itemVehicleId) ? "FAILED" : "WAITING_TEACHER";
        }
        boolean allConfirmed = scope.stream()
                .allMatch(vehicleId -> isVehicleInspectionConfirmed(configJson, vehicleId));
        if (allConfirmed) {
            return "COMPLETED";
        }
        boolean anyFailed = scope.stream()
                .anyMatch(vehicleId -> isVehicleInspectionFailed(configJson, vehicleId)
                        && !isVehicleInspectionConfirmed(configJson, vehicleId));
        return anyFailed ? "FAILED" : "WAITING_TEACHER";
    }

    private String guideActualHeadcountStatus(
            UUID planItemId,
            UUID itemVehicleId,
            List<UUID> myVehicleIds) {
        String configJson = planJdbcRepository.findActualHeadcountConfig(planItemId);
        if (configJson == null) {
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

    private String guideAttendanceStatus(UUID planItemId, List<UUID> vehicleIds) {
        List<Map<String, Object>> latestPerVehicle =
                planJdbcRepository.findLatestAttendanceStatusPerVehicle(planItemId, vehicleIds);
        if (latestPerVehicle.isEmpty()) {
            return "NOT_STARTED";
        }
        boolean allClosed = latestPerVehicle.stream()
                .allMatch(row -> "CLOSED".equals(row.get("status")));
        if (allClosed && latestPerVehicle.size() >= vehicleIds.size()) {
            return "COMPLETED";
        }
        boolean anyOpen = latestPerVehicle.stream()
                .anyMatch(row -> "OPEN".equals(row.get("status")));
        return anyOpen ? "IN_PROGRESS" : "NOT_STARTED";
    }

    private PlanItemExecutionSummary summarizeActualHeadcount(OperationPlanItem item) {
        long total = planJdbcRepository.countVehiclesForPlan(item.getOperationPlanId());
        int totalVehicles = Math.toIntExact(total);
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

    private boolean isVehicleInspectionFailed(String configJson, UUID operationVehicleId) {
        if (!StringUtils.hasText(configJson)) {
            return false;
        }
        try {
            Map<String, Object> config = objectMapper.readValue(configJson, new TypeReference<>() {});
            Object raw = config.get("failures");
            if (!(raw instanceof Map<?, ?> failures) || failures.isEmpty()) {
                return false;
            }
            if (isAwaitingReplacementEntry(failures.get("ALL"))) {
                return true;
            }
            if (operationVehicleId != null
                    && isAwaitingReplacementEntry(failures.get(operationVehicleId.toString()))) {
                return true;
            }
            if (operationVehicleId == null) {
                return failures.values().stream().anyMatch(this::isAwaitingReplacementEntry);
            }
            return false;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isAwaitingReplacementEntry(Object entry) {
        if (!(entry instanceof Map<?, ?> map)) {
            return false;
        }
        // Legacy failures without the flag still block until ops replace clears them.
        if (!map.containsKey("awaitingReplacement")) {
            return true;
        }
        return Boolean.TRUE.equals(map.get("awaitingReplacement"));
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
}
