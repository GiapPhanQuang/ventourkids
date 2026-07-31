package com.ventourkids.features.tourclosing.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.dto.AttendanceSessionResultsResponse;
import com.ventourkids.features.attendance.service.AttendanceSessionService;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.tourclosing.dto.ClosingReadyCheckResponse;
import com.ventourkids.features.tourclosing.dto.CompleteTourRequest;
import com.ventourkids.features.tourclosing.dto.CompleteTourResponse;
import com.ventourkids.features.tourclosing.dto.ConfirmFinalAttendanceRequest;
import com.ventourkids.features.tourclosing.dto.ConfirmHandoverRequest;
import com.ventourkids.features.tourclosing.dto.RejectReportRequest;
import com.ventourkids.features.tourclosing.dto.ReturnDevicesRequest;
import com.ventourkids.features.tourclosing.dto.SubmitFeedbackRequest;
import com.ventourkids.features.tourclosing.dto.TourClosingChecklistResponse;
import com.ventourkids.features.tourclosing.entity.ClosingGates;
import com.ventourkids.features.tourclosing.entity.TourClosingChecklist;
import com.ventourkids.features.tourclosing.entity.TourClosingStatus;
import com.ventourkids.features.tourclosing.repository.TourClosingChecklistRepository;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.service.TrackerAssignmentService;
import com.ventourkids.management.operationplan.dto.OperationPlanDetailResponse;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * WF5 tour closing checklist orchestration.
 * Phase A: gate updates. Phase B: {@link #completeTour} → {@code completeManually}.
 */
@Service
public class TourClosingService {

    private static final Set<IncidentStatus> BLOCKING_INCIDENT_STATUSES = EnumSet.of(
            IncidentStatus.OPEN,
            IncidentStatus.ACKNOWLEDGED,
            IncidentStatus.ESCALATED);

    private final TourClosingChecklistRepository checklistRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final OperationVehicleRepository operationVehicleRepository;
    private final AttendanceSessionService attendanceSessionService;
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TrackerAssignmentService trackerAssignmentService;
    private final GpsDeviceRepository gpsDeviceRepository;
    private final IncidentReportRepository incidentReportRepository;
    private final OperationPlanService operationPlanService;
    private final JdbcTemplate jdbcTemplate;

    public TourClosingService(
            TourClosingChecklistRepository checklistRepository,
            OperationPlanRepository operationPlanRepository,
            OperationVehicleRepository operationVehicleRepository,
            AttendanceSessionService attendanceSessionService,
            TrackerAssignmentRepository trackerAssignmentRepository,
            TrackerAssignmentService trackerAssignmentService,
            GpsDeviceRepository gpsDeviceRepository,
            IncidentReportRepository incidentReportRepository,
            OperationPlanService operationPlanService,
            JdbcTemplate jdbcTemplate) {
        this.checklistRepository = checklistRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.operationVehicleRepository = operationVehicleRepository;
        this.attendanceSessionService = attendanceSessionService;
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.trackerAssignmentService = trackerAssignmentService;
        this.gpsDeviceRepository = gpsDeviceRepository;
        this.incidentReportRepository = incidentReportRepository;
        this.operationPlanService = operationPlanService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public TourClosingChecklistResponse getOrCreate(UUID operationPlanId) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        return TourClosingChecklistResponse.from(checklist);
    }

    @Transactional(readOnly = true)
    public ClosingReadyCheckResponse readyCheck(UUID operationPlanId) {
        TourClosingChecklist checklist = checklistRepository.findByOperationPlanId(operationPlanId)
                .orElseThrow(() -> new AppException("CLS-001", "Closing checklist not found", HttpStatus.NOT_FOUND));
        return toReadyCheck(checklist);
    }

    @Transactional
    public TourClosingChecklistResponse confirmFinalAttendance(
            UUID operationPlanId, UUID actorAccountId, ConfirmFinalAttendanceRequest request) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        assertMutable(checklist);

        UUID sessionTourId = loadSessionTourId(request.sessionId());
        if (!operationPlanId.equals(sessionTourId)) {
            throw new AppException("CLS-003", "Attendance session does not belong to this operation plan",
                    HttpStatus.BAD_REQUEST);
        }

        AttendanceSessionResultsResponse results = attendanceSessionService.getResults(request.sessionId());
        Map<String, Integer> summary = results.summary() != null ? results.summary() : Map.of();
        int expected = summary.getOrDefault("total", 0);
        int present = summary.getOrDefault("present", 0);
        int absent = summary.getOrDefault("absent", 0);
        int pending = summary.getOrDefault("pending", 0);
        int late = summary.getOrDefault("late", 0);

        List<Map<String, Object>> discrepancies = new ArrayList<>();
        if (!"CLOSED".equalsIgnoreCase(results.status())) {
            discrepancies.add(Map.of("reason", "SESSION_NOT_CLOSED", "status", results.status()));
        }
        if (pending > 0) {
            discrepancies.add(Map.of("reason", "PENDING_RECORDS", "pending", pending));
        }
        int accounted = present + absent + late;
        if (expected > 0 && accounted != expected) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("reason", "HEADCOUNT_MISMATCH");
            row.put("expected", expected);
            row.put("accounted", accounted);
            discrepancies.add(row);
        }

        ClosingGates.FinalAttendanceGate gate = new ClosingGates.FinalAttendanceGate();
        gate.setSessionId(request.sessionId());
        gate.setExpected(expected);
        gate.setPresent(present);
        gate.setAbsent(absent);
        gate.setPending(pending);
        gate.setDiscrepancies(discrepancies);
        gate.setOk(discrepancies.isEmpty());
        gate.setConfirmedAt(Instant.now());
        gate.setConfirmedBy(actorAccountId);

        checklist.getGates().setFinalAttendance(gate);
        refreshReadyStatus(checklist);
        return TourClosingChecklistResponse.from(checklistRepository.save(checklist));
    }

    @Transactional
    public TourClosingChecklistResponse confirmHandover(
            UUID operationPlanId, UUID actorAccountId, ConfirmHandoverRequest request) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        assertMutable(checklist);

        ClosingGates.HandoverGate handover = checklist.getGates().getHandover();
        ensureHandoverVehiclesSeeded(operationPlanId, handover);

        ClosingGates.HandoverVehicleEntry entry = handover.getByVehicle().stream()
                .filter(v -> request.operationVehicleId().equals(v.getOperationVehicleId()))
                .findFirst()
                .orElseThrow(() -> new AppException("CLS-004",
                        "Operation vehicle not part of this plan handover list", HttpStatus.BAD_REQUEST));

        entry.setConfirmed(true);
        entry.setConfirmedAt(Instant.now());
        entry.setConfirmedBy(actorAccountId);
        handover.recomputeOk();

        refreshReadyStatus(checklist);
        return TourClosingChecklistResponse.from(checklistRepository.save(checklist));
    }

    @Transactional
    public TourClosingChecklistResponse returnDevices(
            UUID operationPlanId, UUID actorAccountId, ReturnDevicesRequest request) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        assertMutable(checklist);

        List<TrackerAssignment> active = trackerAssignmentRepository
                .findByOperationPlanIdAndActiveTrue(operationPlanId);
        Set<UUID> requestedAssignmentIds = request.assignmentIds() == null
                ? Set.of()
                : request.assignmentIds().stream().filter(Objects::nonNull).collect(Collectors.toSet());
        Set<String> requestedCodes = normalizeCodes(request.deviceCodes());

        if (requestedAssignmentIds.isEmpty() && requestedCodes.isEmpty()) {
            throw new AppException("CLS-005", "assignmentIds or deviceCodes required", HttpStatus.BAD_REQUEST);
        }

        ClosingGates.DevicesGate devices = checklist.getGates().getDevices();
        devices.setExpectedCodes(collectExpectedDeviceCodes(operationPlanId, active));

        Set<String> returned = new LinkedHashSet<>(devices.getReturnedCodes());
        Set<UUID> returnedIds = new LinkedHashSet<>(devices.getReturnedAssignmentIds());

        for (TrackerAssignment assignment : active) {
            String code = gpsDeviceRepository.findById(assignment.getDeviceId())
                    .map(GpsDevice::getDeviceCode)
                    .orElse("");
            boolean match = requestedAssignmentIds.contains(assignment.getId())
                    || (StringUtils.hasText(code) && requestedCodes.contains(code.trim().toUpperCase(Locale.ROOT)));
            if (!match) {
                continue;
            }
            trackerAssignmentService.unassignTracker(assignment.getId());
            returnedIds.add(assignment.getId());
            if (StringUtils.hasText(code)) {
                returned.add(code.trim().toUpperCase(Locale.ROOT));
            }
        }

        // Vehicle-level tracker codes without assignment row: accept code return metadata only
        for (String code : requestedCodes) {
            returned.add(code);
        }

        devices.setReturnedCodes(new ArrayList<>(returned));
        devices.setReturnedAssignmentIds(new ArrayList<>(returnedIds));
        devices.setOk(false); // operator must inspect
        devices.setInspectedAt(null);
        devices.setInspectedBy(null);

        refreshReadyStatus(checklist);
        return TourClosingChecklistResponse.from(checklistRepository.save(checklist));
    }

    @Transactional
    public TourClosingChecklistResponse inspectDevices(UUID operationPlanId, UUID actorAccountId) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        assertMutable(checklist);

        List<TrackerAssignment> stillActive = trackerAssignmentRepository
                .findByOperationPlanIdAndActiveTrue(operationPlanId);
        ClosingGates.DevicesGate devices = checklist.getGates().getDevices();
        List<String> expected = collectExpectedDeviceCodes(operationPlanId, stillActive);
        if (expected.isEmpty()) {
            expected = new ArrayList<>(devices.getExpectedCodes());
        }
        devices.setExpectedCodes(expected);

        Set<String> returned = normalizeCodes(devices.getReturnedCodes());
        List<String> missing = expected.stream()
                .filter(code -> !returned.contains(code))
                .toList();

        boolean ok = stillActive.isEmpty() && missing.isEmpty();
        devices.setOk(ok);
        devices.setInspectedBy(actorAccountId);
        devices.setInspectedAt(Instant.now());

        refreshReadyStatus(checklist);
        return TourClosingChecklistResponse.from(checklistRepository.save(checklist));
    }

    @Transactional
    public TourClosingChecklistResponse refreshIncidents(UUID operationPlanId) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        assertMutable(checklist);
        applyIncidentsRefresh(operationPlanId, checklist);
        refreshReadyStatus(checklist);
        return TourClosingChecklistResponse.from(checklistRepository.save(checklist));
    }

    /**
     * Phase B — complete tour when hard gates pass. Calls {@link OperationPlanService#completeManually}
     * then locks the checklist as {@link TourClosingStatus#COMPLETED}. Report gate is not required.
     */
    @Transactional
    public CompleteTourResponse completeTour(
            UUID operationPlanId,
            UUID actorAccountId,
            UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin,
            CompleteTourRequest request) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        assertMutable(checklist);

        OperationPlan plan = operationPlanRepository.findById(operationPlanId)
                .orElseThrow(() -> new AppException("CLS-002", "Operation plan not found", HttpStatus.NOT_FOUND));
        if (plan.getStatus() != OperationPlanStatus.IN_PROGRESS) {
            throw new AppException("CLS-010", "Operation plan must be IN_PROGRESS to complete via closing",
                    HttpStatus.CONFLICT);
        }

        applyIncidentsRefresh(operationPlanId, checklist);
        refreshReadyStatus(checklist);

        if (!checklist.getGates().hardGatesOk()) {
            Map<String, Boolean> hard = checklist.getGates().hardGateFlags();
            List<String> failed = hard.entrySet().stream()
                    .filter(e -> !Boolean.TRUE.equals(e.getValue()))
                    .map(Map.Entry::getKey)
                    .toList();
            checklistRepository.save(checklist);
            throw new AppException("CLS-009", "Closing hard gates not satisfied", HttpStatus.CONFLICT,
                    Map.of("failedGates", failed, "hardGates", hard));
        }

        String reason = request != null && StringUtils.hasText(request.reason())
                ? request.reason().trim()
                : "Completed via tour closing checklist";

        OperationPlanDetailResponse planDetail = operationPlanService.completeManually(
                operationPlanId, actorAccountId, actorOperatorProfileId, actorIsManagerOrAdmin, reason, false);

        checklist.setStatus(TourClosingStatus.COMPLETED);
        checklist.setCompletedAt(Instant.now());
        checklist.setCompletedBy(actorAccountId);
        TourClosingChecklist saved = checklistRepository.save(checklist);

        return new CompleteTourResponse(TourClosingChecklistResponse.from(saved), planDetail);
    }

    /**
     * Phase C (BR-105) — generate operation report snapshot after plan COMPLETED and all attendance
     * sessions CLOSED. Does not change plan status.
     */
    @Transactional
    public TourClosingChecklistResponse generateReport(UUID operationPlanId, UUID actorAccountId) {
        assertPlanCompleted(operationPlanId);
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);

        List<Map<String, Object>> openSessions = jdbcTemplate.query("""
                SELECT id::text AS id, status
                FROM attendance_sessions
                WHERE tour_id = ? AND status <> 'CLOSED'
                ORDER BY created_at
                """,
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getString("id"));
                    row.put("status", rs.getString("status"));
                    return row;
                },
                operationPlanId);
        if (!openSessions.isEmpty()) {
            throw new AppException("CLS-012", "All attendance sessions must be CLOSED before report generation",
                    HttpStatus.CONFLICT, Map.of("openSessions", openSessions));
        }

        applyIncidentsRefresh(operationPlanId, checklist);

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("generatedAt", Instant.now().toString());
        snapshot.put("generatedBy", actorAccountId.toString());
        snapshot.put("operationPlanId", operationPlanId.toString());
        snapshot.put("finalAttendance", gateToMap(checklist.getGates().getFinalAttendance()));
        snapshot.put("handover", handoverToMap(checklist.getGates().getHandover()));
        snapshot.put("devices", devicesToMap(checklist.getGates().getDevices()));
        snapshot.put("incidents", incidentsToMap(checklist.getGates().getIncidents()));
        snapshot.put("hardGates", checklist.getGates().hardGateFlags());

        Integer sessionCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM attendance_sessions WHERE tour_id = ?",
                Integer.class,
                operationPlanId);
        snapshot.put("attendanceSessionCount", sessionCount != null ? sessionCount : 0);

        checklist.setReportSnapshot(snapshot);
        ClosingGates.ReportGate report = checklist.getGates().getReport();
        report.setOk(false);
        report.setApprovedAt(null);
        report.setApprovedBy(null);
        report.setRejectionReason(null);

        return TourClosingChecklistResponse.from(checklistRepository.save(checklist));
    }

    /** Phase C — Operator/TM approve generated report snapshot. */
    @Transactional
    public TourClosingChecklistResponse approveReport(UUID operationPlanId, UUID actorAccountId) {
        assertPlanCompleted(operationPlanId);
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        if (checklist.getReportSnapshot() == null || checklist.getReportSnapshot().isEmpty()) {
            throw new AppException("CLS-013", "Report snapshot not generated yet", HttpStatus.CONFLICT);
        }
        ClosingGates.ReportGate report = checklist.getGates().getReport();
        report.setOk(true);
        report.setApprovedBy(actorAccountId);
        report.setApprovedAt(Instant.now());
        report.setRejectionReason(null);
        return TourClosingChecklistResponse.from(checklistRepository.save(checklist));
    }

    /** Phase C — reject report; keeps snapshot for regenerate. */
    @Transactional
    public TourClosingChecklistResponse rejectReport(
            UUID operationPlanId, UUID actorAccountId, RejectReportRequest request) {
        assertPlanCompleted(operationPlanId);
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        if (checklist.getReportSnapshot() == null || checklist.getReportSnapshot().isEmpty()) {
            throw new AppException("CLS-013", "Report snapshot not generated yet", HttpStatus.CONFLICT);
        }
        ClosingGates.ReportGate report = checklist.getGates().getReport();
        report.setOk(false);
        report.setApprovedBy(actorAccountId);
        report.setApprovedAt(Instant.now());
        report.setRejectionReason(request != null && StringUtils.hasText(request.reason())
                ? request.reason().trim()
                : "Rejected");
        return TourClosingChecklistResponse.from(checklistRepository.save(checklist));
    }

    /**
     * Phase C (BR-107) — SchoolRep / Parent append feedback JSON. Does not change plan status.
     */
    @Transactional
    public TourClosingChecklistResponse submitFeedback(
            UUID operationPlanId, UUID actorAccountId, String jwtRole, SubmitFeedbackRequest request) {
        assertPlanCompleted(operationPlanId);
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);

        String role = normalizeFeedbackRole(request.actorRole(), jwtRole);
        if (!"SCHOOL_REPRESENTATIVE".equals(role) && !"PARENT".equals(role)) {
            throw new AppException("CLS-014", "Feedback actorRole must be SCHOOL_REPRESENTATIVE or PARENT",
                    HttpStatus.BAD_REQUEST);
        }
        if (request.rating() == null) {
            throw new AppException("CLS-014", "Feedback rating is required (1-5)", HttpStatus.BAD_REQUEST);
        }

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", UUID.randomUUID().toString());
        entry.put("actorRole", role);
        entry.put("submittedByAccountId", actorAccountId.toString());
        entry.put("rating", request.rating());
        entry.put("comment", request.comment() != null ? request.comment().trim() : "");
        entry.put("targetType", StringUtils.hasText(request.targetType())
                ? request.targetType().trim()
                : "TOUR");
        entry.put("submittedAt", Instant.now().toString());

        List<Map<String, Object>> feedbacks = checklist.getFeedbacks();
        if (feedbacks == null) {
            feedbacks = new ArrayList<>();
            checklist.setFeedbacks(feedbacks);
        }
        feedbacks.add(entry);

        return TourClosingChecklistResponse.from(checklistRepository.save(checklist));
    }

    private void assertPlanCompleted(UUID operationPlanId) {
        OperationPlan plan = operationPlanRepository.findById(operationPlanId)
                .orElseThrow(() -> new AppException("CLS-002", "Operation plan not found", HttpStatus.NOT_FOUND));
        if (plan.getStatus() != OperationPlanStatus.COMPLETED) {
            throw new AppException("CLS-011", "Plan must be COMPLETED before report/feedback (BR-105/107)",
                    HttpStatus.CONFLICT);
        }
    }

    private static String normalizeFeedbackRole(String requested, String jwtRole) {
        String fromRequest = requested != null ? requested.trim().toUpperCase(Locale.ROOT) : "";
        String fromJwt = jwtRole != null ? jwtRole.trim().toUpperCase(Locale.ROOT) : "";
        if (StringUtils.hasText(fromRequest)) {
            return fromRequest;
        }
        return fromJwt;
    }

    private static Map<String, Object> gateToMap(ClosingGates.FinalAttendanceGate g) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", g.isOk());
        m.put("sessionId", g.getSessionId() != null ? g.getSessionId().toString() : null);
        m.put("expected", g.getExpected());
        m.put("present", g.getPresent());
        m.put("absent", g.getAbsent());
        m.put("pending", g.getPending());
        return m;
    }

    private static Map<String, Object> handoverToMap(ClosingGates.HandoverGate g) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", g.isOk());
        m.put("confirmedCount", g.getByVehicle().stream().filter(ClosingGates.HandoverVehicleEntry::isConfirmed).count());
        m.put("vehicleCount", g.getByVehicle().size());
        return m;
    }

    private static Map<String, Object> devicesToMap(ClosingGates.DevicesGate g) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", g.isOk());
        m.put("expectedCodes", g.getExpectedCodes());
        m.put("returnedCodes", g.getReturnedCodes());
        return m;
    }

    private static Map<String, Object> incidentsToMap(ClosingGates.IncidentsGate g) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", g.isOk());
        m.put("openCount", g.getOpenCount());
        m.put("openIncidentIds", g.getOpenIncidentIds().stream().map(UUID::toString).toList());
        return m;
    }

    private void applyIncidentsRefresh(UUID operationPlanId, TourClosingChecklist checklist) {
        List<IncidentReport> reports = incidentReportRepository
                .findByTourInstanceIdOrderByCreatedAtDesc(operationPlanId);
        List<IncidentReport> blocking = reports.stream()
                .filter(r -> BLOCKING_INCIDENT_STATUSES.contains(r.getStatus()))
                .toList();

        ClosingGates.IncidentsGate gate = new ClosingGates.IncidentsGate();
        gate.setOpenCount(blocking.size());
        gate.setOpenIncidentIds(blocking.stream().map(IncidentReport::getId).toList());
        gate.setOk(blocking.isEmpty());
        gate.setRefreshedAt(Instant.now());
        checklist.getGates().setIncidents(gate);
    }

    private TourClosingChecklist loadOrCreate(UUID operationPlanId) {
        OperationPlan plan = operationPlanRepository.findById(operationPlanId)
                .orElseThrow(() -> new AppException("CLS-002", "Operation plan not found", HttpStatus.NOT_FOUND));

        return checklistRepository.findByOperationPlanId(operationPlanId)
                .orElseGet(() -> {
                    if (plan.getStatus() != OperationPlanStatus.IN_PROGRESS
                            && plan.getStatus() != OperationPlanStatus.COMPLETED) {
                        throw new AppException("CLS-007",
                                "Closing checklist is only available when plan is IN_PROGRESS or COMPLETED",
                                HttpStatus.CONFLICT);
                    }
                    TourClosingChecklist created = new TourClosingChecklist();
                    created.setOperationPlanId(operationPlanId);
                    created.setStatus(TourClosingStatus.IN_PROGRESS);
                    ClosingGates gates = ClosingGates.template();
                    ensureHandoverVehiclesSeeded(operationPlanId, gates.getHandover());
                    List<TrackerAssignment> active = trackerAssignmentRepository
                            .findByOperationPlanIdAndActiveTrue(operationPlanId);
                    gates.getDevices().setExpectedCodes(collectExpectedDeviceCodes(operationPlanId, active));
                    created.setGates(gates);
                    return checklistRepository.save(created);
                });
    }

    private void ensureHandoverVehiclesSeeded(UUID operationPlanId, ClosingGates.HandoverGate handover) {
        List<OperationVehicle> vehicles = operationVehicleRepository
                .findByOperationPlanIdOrderByCreatedAtAsc(operationPlanId);
        if (vehicles.isEmpty()) {
            return;
        }
        Set<UUID> existing = handover.getByVehicle().stream()
                .map(ClosingGates.HandoverVehicleEntry::getOperationVehicleId)
                .collect(Collectors.toSet());
        for (OperationVehicle vehicle : vehicles) {
            if (existing.contains(vehicle.getId())) {
                continue;
            }
            ClosingGates.HandoverVehicleEntry entry = new ClosingGates.HandoverVehicleEntry();
            entry.setOperationVehicleId(vehicle.getId());
            entry.setLabel(resolveVehicleLabel(vehicle));
            entry.setConfirmed(false);
            handover.getByVehicle().add(entry);
        }
        handover.recomputeOk();
    }

    private static String resolveVehicleLabel(OperationVehicle vehicle) {
        if (StringUtils.hasText(vehicle.getExternalLabel())) {
            return vehicle.getExternalLabel();
        }
        if (StringUtils.hasText(vehicle.getPlateNumber())) {
            return vehicle.getPlateNumber();
        }
        return vehicle.getVehicleType();
    }

    private List<String> collectExpectedDeviceCodes(UUID operationPlanId, List<TrackerAssignment> activeHint) {
        Set<String> codes = new LinkedHashSet<>();
        List<TrackerAssignment> active = activeHint != null
                ? activeHint
                : trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId);
        for (TrackerAssignment assignment : active) {
            gpsDeviceRepository.findById(assignment.getDeviceId())
                    .map(GpsDevice::getDeviceCode)
                    .filter(StringUtils::hasText)
                    .ifPresent(code -> codes.add(code.trim().toUpperCase(Locale.ROOT)));
        }
        for (OperationVehicle vehicle : operationVehicleRepository
                .findByOperationPlanIdOrderByCreatedAtAsc(operationPlanId)) {
            if (StringUtils.hasText(vehicle.getTrackerDeviceCode())) {
                codes.add(vehicle.getTrackerDeviceCode().trim().toUpperCase(Locale.ROOT));
            }
        }
        return new ArrayList<>(codes);
    }

    private UUID loadSessionTourId(UUID sessionId) {
        List<UUID> rows = jdbcTemplate.query(
                "SELECT tour_id FROM attendance_sessions WHERE id = ?",
                (rs, rowNum) -> rs.getObject("tour_id", UUID.class),
                sessionId);
        if (CollectionUtils.isEmpty(rows) || rows.get(0) == null) {
            throw new AppException("CLS-003", "Attendance session not found", HttpStatus.NOT_FOUND);
        }
        return rows.get(0);
    }

    private void assertMutable(TourClosingChecklist checklist) {
        if (checklist.getStatus() == TourClosingStatus.COMPLETED
                || checklist.getStatus() == TourClosingStatus.REJECTED) {
            throw new AppException("CLS-008", "Closing checklist is locked", HttpStatus.CONFLICT);
        }
    }

    private void refreshReadyStatus(TourClosingChecklist checklist) {
        if (checklist.getStatus() == TourClosingStatus.COMPLETED
                || checklist.getStatus() == TourClosingStatus.REJECTED) {
            return;
        }
        checklist.setStatus(checklist.getGates().hardGatesOk()
                ? TourClosingStatus.READY_TO_COMPLETE
                : TourClosingStatus.IN_PROGRESS);
    }

    private ClosingReadyCheckResponse toReadyCheck(TourClosingChecklist checklist) {
        Map<String, Boolean> hard = checklist.getGates().hardGateFlags();
        List<String> failed = hard.entrySet().stream()
                .filter(e -> !Boolean.TRUE.equals(e.getValue()))
                .map(Map.Entry::getKey)
                .toList();
        boolean ready = failed.isEmpty();
        return new ClosingReadyCheckResponse(
                checklist.getOperationPlanId(),
                checklist.getStatus(),
                ready,
                hard,
                checklist.getGates().getReport().isOk(),
                failed);
    }

    private static Set<String> normalizeCodes(List<String> codes) {
        if (codes == null) {
            return Set.of();
        }
        return codes.stream()
                .filter(StringUtils::hasText)
                .map(c -> c.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
