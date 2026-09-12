package com.ventourkids.features.tourclosing.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.dto.AttendanceSessionResultsResponse;
import com.ventourkids.features.attendance.service.AttendanceSessionService;
import com.ventourkids.features.attendance.service.VehicleInspectionService;
import com.ventourkids.features.booking.pricing.ProposalMoney;
import com.ventourkids.features.incident.entity.IncidentEvidenceItem;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.incident.service.IncidentDisplayContextService;
import com.ventourkids.features.attendance.service.ActualHeadcountService;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.tourclosing.dto.ClosingReadyCheckResponse;
import com.ventourkids.features.tourclosing.dto.CompleteTourRequest;
import com.ventourkids.features.tourclosing.dto.CompleteTourResponse;
import com.ventourkids.features.tourclosing.dto.ConfirmFinalAttendanceRequest;
import com.ventourkids.features.tourclosing.dto.RejectReportRequest;
import com.ventourkids.features.tourclosing.dto.SubmitFeedbackRequest;
import com.ventourkids.features.tourclosing.dto.TourClosingChecklistResponse;
import com.ventourkids.features.tourclosing.entity.ClosingGates;
import com.ventourkids.features.tourclosing.entity.TourClosingChecklist;
import com.ventourkids.features.tourclosing.entity.TourClosingStatus;
import com.ventourkids.features.tourclosing.repository.TourClosingChecklistRepository;
import com.ventourkids.management.operationplan.dto.OperationPlanDetailResponse;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import com.ventourkids.features.tourclosing.repository.TourClosingJdbcRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * WF5 tour closing checklist orchestration.
 * Phase A: gate updates. Phase B: {@link #completeTour} → {@code completeManually}.
 */
@Service
public class TourClosingService {

    private static final Logger log = LoggerFactory.getLogger(TourClosingService.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final Set<IncidentStatus> BLOCKING_INCIDENT_STATUSES = EnumSet.of(
            IncidentStatus.OPEN,
            IncidentStatus.ACKNOWLEDGED,
            IncidentStatus.ESCALATED);

    private final TourClosingChecklistRepository checklistRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final OperationVehicleRepository operationVehicleRepository;
    private final OperationVehicleRosterRepository operationVehicleRosters;
    private final AttendanceSessionService attendanceSessionService;
    private final IncidentReportRepository incidentReportRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final OperationPlanService operationPlanService;
    private final ActualHeadcountService actualHeadcountService;
    private final ClosingReportExportService closingReportExportService;
    private final TourClosingJdbcRepository tourClosingJdbcRepository;
    private final IncidentDisplayContextService incidentDisplayContextService;
    private final VehicleInspectionService vehicleInspectionService;
    private final ObjectProvider<TourClosingService> self;

    public TourClosingService(
            TourClosingChecklistRepository checklistRepository,
            OperationPlanRepository operationPlanRepository,
            OperationVehicleRepository operationVehicleRepository,
            OperationVehicleRosterRepository operationVehicleRosters,
            AttendanceSessionService attendanceSessionService,
            IncidentReportRepository incidentReportRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            OperationPlanService operationPlanService,
            ActualHeadcountService actualHeadcountService,
            ClosingReportExportService closingReportExportService,
            TourClosingJdbcRepository tourClosingJdbcRepository,
            IncidentDisplayContextService incidentDisplayContextService,
            VehicleInspectionService vehicleInspectionService,
            ObjectProvider<TourClosingService> self) {
        this.checklistRepository = checklistRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.operationVehicleRepository = operationVehicleRepository;
        this.operationVehicleRosters = operationVehicleRosters;
        this.attendanceSessionService = attendanceSessionService;
        this.incidentReportRepository = incidentReportRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.operationPlanService = operationPlanService;
        this.actualHeadcountService = actualHeadcountService;
        this.closingReportExportService = closingReportExportService;
        this.tourClosingJdbcRepository = tourClosingJdbcRepository;
        this.incidentDisplayContextService = incidentDisplayContextService;
        this.vehicleInspectionService = vehicleInspectionService;
        this.self = self;
    }

    @Transactional
    public TourClosingChecklistResponse getOrCreate(UUID operationPlanId) {
        return getOrCreate(operationPlanId, null);
    }

    @Transactional
    public TourClosingChecklistResponse getOrCreate(UUID operationPlanId, UUID actorAccountId) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        if (checklist.getStatus() != TourClosingStatus.COMPLETED
                && checklist.getStatus() != TourClosingStatus.REJECTED) {
            ensureHandoverVehiclesSeeded(operationPlanId, checklist.getGates().getHandover());
            // Recover when DROPOFF was completed but closing sync failed earlier (e.g. JSON deserialize).
            backfillHandoverFromCompletedDropoffs(operationPlanId, checklist);
            refreshReadyStatus(checklist);
            checklist = checklistRepository.save(checklist);
            // Defer REQUIRES_NEW auto-complete until after this TX releases its pool connection.
            scheduleAutoComplete(operationPlanId, actorAccountId);
            // Response may still be pre-complete; client refreshes after COMPLETED.
        } else if (checklist.getReportSnapshot() != null && !checklist.getReportSnapshot().isEmpty()) {
            // One local query: snapshot may have been taken before DROPOFF DEPARTURE committed.
            try {
                refreshSnapshotCheckpoints(checklist);
                checklist = checklistRepository.save(checklist);
            } catch (RuntimeException ex) {
                // Keep serving the frozen snapshot if live enrichment fails (incidents/headcount).
                log.warn("refreshSnapshotCheckpoints failed for {}: {}", operationPlanId, ex.getMessage());
            }
        }
        return TourClosingChecklistResponse.from(checklist);
    }

    /** Refresh tour headcount/money + final attendance into report snapshot (new map for JPA JSON dirty). */
    private void enrichReportSnapshot(TourClosingChecklist checklist) {
        if (checklist.getReportSnapshot() == null || checklist.getReportSnapshot().isEmpty()) {
            return;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>(checklist.getReportSnapshot());
        ClosingGates.FinalAttendanceGate finalGate = checklist.getGates().getFinalAttendance();
        applyTourWideFinalAttendanceCounts(finalGate, checklist.getOperationPlanId());
        snapshot.put("finalAttendance", gateToMap(finalGate));
        snapshot.put("tour", loadTourInfoForReport(checklist.getOperationPlanId()));
        checklist.setReportSnapshot(snapshot);
    }

    /** Reload checkpoint confirmation times into an existing report snapshot (local DB only). */
    private void refreshSnapshotCheckpoints(TourClosingChecklist checklist) {
        Map<String, Object> snapshot = checklist.getReportSnapshot();
        if (snapshot == null || snapshot.isEmpty()) {
            return;
        }
        Map<String, Object> next = new LinkedHashMap<>(snapshot);
        next.put("checkpoints", loadCheckpointsForReport(checklist.getOperationPlanId()));
        next.put("incidentsDetail", loadIncidentsForReport(checklist.getOperationPlanId()));
        next.put("vehicleInspections",
                vehicleInspectionService.listFailureHistoryForReport(checklist.getOperationPlanId()));
        Object tourRaw = next.get("tour");
        if (tourRaw instanceof Map<?, ?> tourMap) {
            Map<String, Object> tour = new LinkedHashMap<>();
            tourMap.forEach((k, v) -> tour.put(String.valueOf(k), v));
            List<Map<String, Object>> actualHeadcounts = loadActualHeadcounts(checklist.getOperationPlanId());
            if (!actualHeadcounts.isEmpty()) {
                tour.put("actualHeadcounts", actualHeadcounts);
            }
            next.put("tour", tour);
        }
        checklist.setReportSnapshot(next);
    }

    /**
     * Register auto-complete after the <em>caller</em> transaction commits.
     * Must not be invoked from {@link #syncHandoverAfterDropoff} (REQUIRES_NEW): that would
     * snapshot checkpoints before the Guide DEPARTURE row is visible.
     */
    public void requestAutoCompleteAfterCommit(UUID operationPlanId, UUID actorAccountId) {
        scheduleAutoComplete(operationPlanId, actorAccountId);
    }

    /**
     * Run auto-complete in a fresh transaction after the current one commits.
     * Avoids holding Hikari connection #1 while REQUIRES_NEW waits for connection #2 (pool size 2).
     */
    private void scheduleAutoComplete(UUID operationPlanId, UUID actorAccountId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        self.getObject().tryAutoCompleteIfReady(operationPlanId, actorAccountId);
                    } catch (RuntimeException ex) {
                        log.warn("Deferred auto-complete failed for plan={}: {}", operationPlanId, ex.getMessage());
                    }
                }
            });
            return;
        }
        self.getObject().tryAutoCompleteIfReady(operationPlanId, actorAccountId);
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
        int sessionExpected = summary.getOrDefault("total", 0);
        int sessionPresent = summary.getOrDefault("present", 0);
        int sessionAbsent = summary.getOrDefault("absent", 0);
        int sessionPending = summary.getOrDefault("pending", 0);
        int late = summary.getOrDefault("late", 0);

        List<Map<String, Object>> discrepancies = new ArrayList<>();
        if (!"CLOSED".equalsIgnoreCase(results.status())) {
            discrepancies.add(Map.of("reason", "SESSION_NOT_CLOSED", "status", results.status()));
        }
        if (sessionPending > 0) {
            discrepancies.add(Map.of("reason", "PENDING_RECORDS", "pending", sessionPending));
        }
        int accounted = sessionPresent + sessionAbsent + late;
        if (sessionExpected > 0 && accounted != sessionExpected) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("reason", "HEADCOUNT_MISMATCH");
            row.put("expected", sessionExpected);
            row.put("accounted", accounted);
            discrepancies.add(row);
        }

        ClosingGates.FinalAttendanceGate gate = new ClosingGates.FinalAttendanceGate();
        gate.setDiscrepancies(discrepancies);
        gate.setOk(discrepancies.isEmpty());
        gate.setConfirmedAt(Instant.now());
        gate.setConfirmedBy(actorAccountId);
        // Persist tour-wide headcount (all roster students), not only this session's vehicle.
        applyTourWideFinalAttendanceCounts(gate, operationPlanId);
        gate.setSessionId(request.sessionId());

        checklist.getGates().setFinalAttendance(gate);
        refreshReadyStatus(checklist);
        TourClosingChecklist saved = checklistRepository.save(checklist);
        scheduleAutoComplete(operationPlanId, actorAccountId);
        return TourClosingChecklistResponse.from(
                checklistRepository.findByOperationPlanId(operationPlanId).orElse(saved));
    }

    /**
     * WF5 — After Guide completes DROPOFF checkpoint (required attendance already done),
     * auto-confirm handover for that vehicle. When every plan vehicle is confirmed,
     * also mark {@code finalAttendance} OK (UI: “Bàn giao học sinh”).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void syncHandoverAfterDropoff(
            UUID operationPlanId,
            UUID operationVehicleId,
            UUID actorAccountId,
            UUID dropoffCheckpointId) {
        OperationPlan plan = operationPlanRepository.findById(operationPlanId)
                .orElseThrow(() -> new AppException("CLS-002", "Operation plan not found", HttpStatus.NOT_FOUND));
        if (plan.getStatus() != OperationPlanStatus.IN_PROGRESS) {
            return;
        }

        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        if (checklist.getStatus() == TourClosingStatus.COMPLETED
                || checklist.getStatus() == TourClosingStatus.REJECTED) {
            return;
        }

        ClosingGates.HandoverGate handover = checklist.getGates().getHandover();
        ensureHandoverVehiclesSeeded(operationPlanId, handover);

        ClosingGates.HandoverVehicleEntry entry = handover.getByVehicle().stream()
                .filter(v -> operationVehicleId.equals(v.getOperationVehicleId()))
                .findFirst()
                .orElseThrow(() -> new AppException("CLS-004",
                        "Operation vehicle not part of this plan handover list", HttpStatus.BAD_REQUEST));

        if (!entry.isDropoffConfirmed()) {
            entry.setConfirmed(true);
            entry.setConfirmedAt(Instant.now());
            entry.setConfirmedBy(actorAccountId);
            entry.setConfirmedSource("DROPOFF");
        }
        applyVehicleDisplay(entry, findVehicle(operationPlanId, operationVehicleId));
        handover.recomputeOk();

        if (handover.isOk()) {
            markFinalAttendanceFromDropoff(checklist, operationPlanId, actorAccountId);
        }

        refreshReadyStatus(checklist);
        checklistRepository.save(checklist);
    }

    /**
     * Apply DROPOFF handover confirms from existing checkpoint DEPARTURE events
     * (idempotent — safe when sync after completeCheckpoint was skipped or failed).
     */
    private void backfillHandoverFromCompletedDropoffs(
            UUID operationPlanId, TourClosingChecklist checklist) {
        List<Map<String, Object>> completed = findCompletedDropoffs(operationPlanId);
        if (CollectionUtils.isEmpty(completed)) {
            return;
        }

        ClosingGates.HandoverGate handover = checklist.getGates().getHandover();
        boolean changed = false;
        UUID lastActorId = null;

        for (Map<String, Object> row : completed) {
            UUID vehicleId = (UUID) row.get("operationVehicleId");
            UUID actorId = (UUID) row.get("actorAccountId");
            Instant occurredAt = (Instant) row.get("occurredAt");

            ClosingGates.HandoverVehicleEntry entry = handover.getByVehicle().stream()
                    .filter(v -> vehicleId.equals(v.getOperationVehicleId()))
                    .findFirst()
                    .orElse(null);
            if (entry == null || entry.isDropoffConfirmed()) {
                continue;
            }

            entry.setConfirmed(true);
            entry.setConfirmedAt(occurredAt != null ? occurredAt : Instant.now());
            entry.setConfirmedBy(actorId);
            entry.setConfirmedSource("DROPOFF");
            applyVehicleDisplay(entry, findVehicle(operationPlanId, vehicleId));
            changed = true;
            lastActorId = actorId;
        }

        if (!changed) {
            return;
        }

        handover.recomputeOk();
        if (handover.isOk()) {
            markFinalAttendanceFromDropoff(checklist, operationPlanId, lastActorId);
        }
    }

    private List<Map<String, Object>> findCompletedDropoffs(UUID operationPlanId) {
        return tourClosingJdbcRepository.findCompletedDropoffs(operationPlanId);
    }

    /**
     * When all vehicles finished DROPOFF attendance/handover, treat final-attendance hard gate as OK.
     * Counts are tour-wide (all ACTIVE roster students / all DROPOFF sessions), not a single vehicle.
     */
    private void markFinalAttendanceFromDropoff(
            TourClosingChecklist checklist,
            UUID operationPlanId,
            UUID actorAccountId) {
        ClosingGates.FinalAttendanceGate gate = checklist.getGates().getFinalAttendance();
        applyTourWideFinalAttendanceCounts(gate, operationPlanId);
        if (gate.isOk()) {
            return;
        }

        gate.setOk(true);
        gate.setDiscrepancies(List.of(Map.of(
                "reason", "AUTO_FROM_DROPOFF",
                "note", "All vehicles confirmed handover after DROPOFF attendance (tour-wide)")));
        gate.setConfirmedAt(Instant.now());
        gate.setConfirmedBy(actorAccountId);
    }

    /**
     * Aggregate DROPOFF attendance across every vehicle on the plan.
     * {@code expected} = ACTIVE roster students on the tour (not one bus).
     */
    private void applyTourWideFinalAttendanceCounts(ClosingGates.FinalAttendanceGate gate, UUID operationPlanId) {
        Map<String, Object> totals = aggregateTourDropoffAttendance(operationPlanId);
        Object sessionId = totals.get("sessionId");
        if (sessionId instanceof UUID uuid) {
            gate.setSessionId(uuid);
        } else if (sessionId instanceof String s && StringUtils.hasText(s)) {
            try {
                gate.setSessionId(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
                // keep existing
            }
        }
        gate.setExpected(((Number) totals.getOrDefault("expected", 0)).intValue());
        gate.setPresent(((Number) totals.getOrDefault("present", 0)).intValue());
        gate.setAbsent(((Number) totals.getOrDefault("absent", 0)).intValue());
        gate.setPending(((Number) totals.getOrDefault("pending", 0)).intValue());
    }

    private Map<String, Object> aggregateTourDropoffAttendance(UUID operationPlanId) {
        int expected = countTourStudents(operationPlanId);
        Map<String, Object> fromSql = summarizeDropoffAttendanceSql(operationPlanId);
        int present = ((Number) fromSql.getOrDefault("present", 0)).intValue();
        int absent = ((Number) fromSql.getOrDefault("absent", 0)).intValue();
        int pending = ((Number) fromSql.getOrDefault("pending", 0)).intValue();
        int late = ((Number) fromSql.getOrDefault("late", 0)).intValue();
        int sessionCount = ((Number) fromSql.getOrDefault("sessionCount", 0)).intValue();
        Object sessionId = fromSql.get("sessionId");

        if (sessionCount == 0) {
            // Fallback to Java path if SQL returned nothing.
            List<UUID> sessionIds = findClosedDropoffSessionsTourWide(operationPlanId);
            if (!sessionIds.isEmpty()) {
                sessionId = sessionIds.get(0).toString();
                sessionCount = sessionIds.size();
                Map<String, Integer> byStatus = summarizeDropoffRecordsAcrossSessions(sessionIds);
                present = byStatus.getOrDefault("present", 0);
                absent = byStatus.getOrDefault("absent", 0);
                pending = byStatus.getOrDefault("pending", 0);
                late = byStatus.getOrDefault("late", 0);
            }
        }

        int accounted = present + absent + pending + late;
        if (expected <= 0) {
            expected = accounted;
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("expected", expected);
        m.put("present", present);
        m.put("absent", absent);
        m.put("pending", pending);
        m.put("late", late);
        m.put("sessionId", sessionId != null ? sessionId.toString() : null);
        m.put("sessionCount", sessionCount);
        return m;
    }

    /**
     * Sum attendance across latest CLOSED DROPOFF session of every vehicle on the plan.
     */
    private Map<String, Object> summarizeDropoffAttendanceSql(UUID operationPlanId) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("present", 0);
        out.put("absent", 0);
        out.put("pending", 0);
        out.put("late", 0);
        out.put("sessionCount", 0);
        out.put("sessionId", null);
        try {
            List<Map<String, Object>> sessions = tourClosingJdbcRepository.findDropoffAttendanceSessions(operationPlanId);
            if (sessions.isEmpty()) {
                return out;
            }
            out.put("sessionCount", sessions.size());
            out.put("sessionId", sessions.get(0).get("session_id"));

            List<Object> ids = sessions.stream().map(r -> r.get("session_id")).toList();
            List<Map<String, Object>> rows = tourClosingJdbcRepository.findAttendanceRecordsSummary(ids);
            for (Map<String, Object> row : rows) {
                String status = String.valueOf(row.get("status"));
                int count = ((Number) row.get("count")).intValue();
                out.put(status, count);
            }
        } catch (RuntimeException ex) {
            log.warn("summarizeDropoffAttendanceSql failed for {}: {}", operationPlanId, ex.getMessage());
        }
        return out;
    }

    /**
     * Tour headcount: max of active roster, vehicle assignments, booking expected, ACCEPTED proposal.
     */
    private int countTourStudents(UUID operationPlanId) {
        int roster = tourClosingJdbcRepository.countActiveRosterStudents(operationPlanId);
        int assigned = tourClosingJdbcRepository.countAssignedVehicleRosterStudents(operationPlanId);
        int bookingExpected = 0;
        int proposalStudents = 0;
        try {
            List<Map<String, Object>> rows = tourClosingJdbcRepository.findTourCountInfo(operationPlanId);
            if (!rows.isEmpty()) {
                Object exp = rows.get(0).get("expected_count");
                Object prop = rows.get(0).get("proposal_count");
                if (exp instanceof Number n) {
                    bookingExpected = n.intValue();
                }
                if (prop instanceof Number n) {
                    proposalStudents = n.intValue();
                }
            }
        } catch (RuntimeException ignored) {
            // keep zeros
        }
        return Math.max(Math.max(roster, assigned), Math.max(bookingExpected, proposalStudents));
    }

    /**
     * One latest CLOSED attendance session per vehicle — prefer DROPOFF, else any closed session.
     */
    private List<UUID> findClosedDropoffSessionsTourWide(UUID operationPlanId) {
        try {
            if (tourClosingJdbcRepository.hasAttendanceSessionVehicleColumn()) {
                List<UUID> perVehicle = tourClosingJdbcRepository.findClosedDropoffSessionsPerVehicle(operationPlanId);
                if (!CollectionUtils.isEmpty(perVehicle)) {
                    return perVehicle;
                }
                return tourClosingJdbcRepository.findClosedDropoffSessionsByCheckpointDropoff(operationPlanId);
            }
            return tourClosingJdbcRepository.findClosedDropoffSessionsBasic(operationPlanId);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }
    private Map<String, Integer> summarizeDropoffRecordsAcrossSessions(List<UUID> sessionIds) {
        Map<String, Integer> summary = new LinkedHashMap<>();
        summary.put("present", 0);
        summary.put("absent", 0);
        summary.put("pending", 0);
        summary.put("late", 0);
        if (CollectionUtils.isEmpty(sessionIds)) {
            return summary;
        }
        boolean any = false;
        for (UUID sessionId : sessionIds) {
            try {
                AttendanceSessionResultsResponse results = attendanceSessionService.getResults(sessionId);
                Map<String, Integer> s = results.summary() != null ? results.summary() : Map.of();
                summary.merge("present", s.getOrDefault("present", 0), Integer::sum);
                summary.merge("absent", s.getOrDefault("absent", 0), Integer::sum);
                summary.merge("pending", s.getOrDefault("pending", 0), Integer::sum);
                summary.merge("late", s.getOrDefault("late", 0), Integer::sum);
                any = true;
            } catch (RuntimeException ignored) {
                // try next session
            }
        }
        if (any) {
            return summary;
        }
        try {
            String rosterCol = tourClosingJdbcRepository.hasAttendanceRosterStudentColumn()
                    ? "roster_student_id" : "student_id";
            List<Map<String, Object>> rows = tourClosingJdbcRepository.findDropoffRecordsBySessionIds(rosterCol, sessionIds);
            for (Map<String, Object> row : rows) {
                String status = String.valueOf(row.get("status"));
                int count = ((Number) row.get("count")).intValue();
                summary.merge(status, count, Integer::sum);
            }
        } catch (RuntimeException ignored) {
            // leave zeros
        }
        return summary;
    }

    @Transactional
    public TourClosingChecklistResponse refreshIncidents(UUID operationPlanId) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        assertMutable(checklist);
        applyIncidentsRefresh(operationPlanId, checklist);
        refreshReadyStatus(checklist);
        TourClosingChecklist saved = checklistRepository.save(checklist);
        scheduleAutoComplete(operationPlanId, null);
        return TourClosingChecklistResponse.from(
                checklistRepository.findByOperationPlanId(operationPlanId).orElse(saved));
    }

    /**
     * When all hard gates are OK, auto-complete the operation plan and generate the post-tour report.
     * Safe to call repeatedly (idempotent).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void tryAutoCompleteIfReady(UUID operationPlanId, UUID actorAccountId) {
        try {
            TourClosingChecklist checklist = checklistRepository.findByOperationPlanId(operationPlanId)
                    .orElse(null);
            if (checklist == null
                    || checklist.getStatus() == TourClosingStatus.COMPLETED
                    || checklist.getStatus() == TourClosingStatus.REJECTED) {
                return;
            }

            OperationPlan plan = operationPlanRepository.findById(operationPlanId).orElse(null);
            if (plan == null || plan.getStatus() != OperationPlanStatus.IN_PROGRESS) {
                return;
            }

            applyIncidentsRefresh(operationPlanId, checklist);
            if (!checklist.getGates().hardGatesOk()) {
                refreshReadyStatus(checklist);
                checklistRepository.save(checklist);
                return;
            }

            UUID completer = actorAccountId != null
                    ? actorAccountId
                    : checklist.getCompletedBy();
            if (completer == null) {
                // Prefer a real account actor from the checklist request; do NOT use
                // leadOperatorStaffProfileId (profile id ≠ account id).
                completer = UUID.fromString("00000000-0000-0000-0000-000000000001");
            }

            operationPlanService.completeFromClosingChecklist(
                    operationPlanId,
                    completer,
                    "AUTO_COMPLETE_CLOSING_GATES");

            checklist.setStatus(TourClosingStatus.COMPLETED);
            checklist.setCompletedAt(Instant.now());
            checklist.setCompletedBy(completer);
            checklistRepository.save(checklist);

            try {
                writeReportSnapshot(checklist, completer);
                checklistRepository.save(checklist);
            } catch (RuntimeException reportEx) {
                log.warn("Auto-complete OK but report generate failed for plan={}: {}",
                        operationPlanId, reportEx.getMessage());
            }
        } catch (RuntimeException ex) {
            log.warn("Auto-complete closing skipped for plan={}: {}", operationPlanId, ex.getMessage(), ex);
        }
    }

    /**
     * Phase B — complete tour when hard gates pass. Calls {@link OperationPlanService#completeManually}
     * then locks the checklist as {@link TourClosingStatus#COMPLETED}. Report gate is not required.
     * Prefer auto-complete; this remains for API compatibility.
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

        OperationPlanDetailResponse planDetail = operationPlanService.completeFromClosingChecklist(
                operationPlanId, actorAccountId, reason);

        checklist.setStatus(TourClosingStatus.COMPLETED);
        checklist.setCompletedAt(Instant.now());
        checklist.setCompletedBy(actorAccountId);
        try {
            writeReportSnapshot(checklist, actorAccountId);
        } catch (RuntimeException ignored) {
            // Report can be regenerated later.
        }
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
        assertAllAttendanceSessionsClosed(operationPlanId);
        writeReportSnapshot(checklist, actorAccountId);
        return TourClosingChecklistResponse.from(checklistRepository.save(checklist));
    }

    /**
     * Export Word: enrich in-memory (jdbcTemplate, no outer TX), render, then short persist.
     */
    public byte[] exportReportDoc(UUID operationPlanId) {
        assertPlanCompleted(operationPlanId);
        TourClosingChecklist checklist = checklistRepository.findByOperationPlanId(operationPlanId)
                .orElseThrow(() -> new AppException("CLS-001", "Closing checklist not found", HttpStatus.NOT_FOUND));
        Map<String, Object> snapshot = checklist.getReportSnapshot();
        if (snapshot == null || snapshot.isEmpty()) {
            throw new AppException("CLS-013", "Report snapshot not generated yet", HttpStatus.CONFLICT);
        }
        try {
            enrichReportSnapshot(checklist);
        } catch (RuntimeException ex) {
            // Still export the frozen snapshot rather than failing the download.
            log.warn("Word export enrich skipped for {}: {}", operationPlanId, ex.getMessage());
        }
        Map<String, Object> enriched = checklist.getReportSnapshot();
        byte[] doc = closingReportExportService.renderDoc(enriched);
        try {
            self.getObject().persistEnrichedReportSnapshot(operationPlanId, enriched, checklist.getGates());
        } catch (RuntimeException ex) {
            log.warn("Word export enrich persist skipped for {}: {}", operationPlanId, ex.getMessage());
        }
        return doc;
    }

    @Transactional
    public void persistEnrichedReportSnapshot(
            UUID operationPlanId,
            Map<String, Object> snapshot,
            ClosingGates gates) {
        TourClosingChecklist checklist = checklistRepository.findByOperationPlanId(operationPlanId)
                .orElse(null);
        if (checklist == null) {
            return;
        }
        checklist.setReportSnapshot(new LinkedHashMap<>(snapshot));
        if (gates != null && gates.getFinalAttendance() != null) {
            checklist.getGates().setFinalAttendance(gates.getFinalAttendance());
        }
        checklistRepository.save(checklist);
    }

    private void assertAllAttendanceSessionsClosed(UUID operationPlanId) {
        List<Map<String, Object>> openSessions = tourClosingJdbcRepository.findOpenAttendanceSessions(operationPlanId);
        if (!openSessions.isEmpty()) {
            throw new AppException("CLS-012", "All attendance sessions must be CLOSED before report generation",
                    HttpStatus.CONFLICT, Map.of("openSessions", openSessions));
        }
    }

    private void writeReportSnapshot(TourClosingChecklist checklist, UUID actorAccountId) {
        UUID operationPlanId = checklist.getOperationPlanId();
        applyIncidentsRefresh(operationPlanId, checklist);

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("generatedAt", Instant.now().toString());
        snapshot.put("generatedBy", actorAccountId != null ? actorAccountId.toString() : null);
        snapshot.put("operationPlanId", operationPlanId.toString());
        snapshot.put("tour", loadTourInfoForReport(operationPlanId));
        snapshot.put("checkpoints", loadCheckpointsForReport(operationPlanId));
        snapshot.put("incidentsDetail", loadIncidentsForReport(operationPlanId));
        snapshot.put("vehicleInspections", vehicleInspectionService.listFailureHistoryForReport(operationPlanId));
        // Always publish tour-wide attendance (all roster students), not a single vehicle session.
        ClosingGates.FinalAttendanceGate finalGate = checklist.getGates().getFinalAttendance();
        applyTourWideFinalAttendanceCounts(finalGate, operationPlanId);
        snapshot.put("finalAttendance", gateToMap(finalGate));
        snapshot.put("handover", handoverToMap(checklist.getGates().getHandover()));
        snapshot.put("incidents", incidentsToMap(checklist.getGates().getIncidents()));
        snapshot.put("hardGates", checklist.getGates().hardGateFlags());

        int sessionCount = tourClosingJdbcRepository.countAttendanceSessions(operationPlanId);
        snapshot.put("attendanceSessionCount", sessionCount);

        checklist.setReportSnapshot(snapshot);
        ClosingGates.ReportGate report = checklist.getGates().getReport();
        report.setOk(false);
        report.setApprovedAt(null);
        report.setApprovedBy(null);
        report.setRejectionReason(null);
    }

    private Map<String, Object> loadTourInfoForReport(UUID operationPlanId) {
        Map<String, Object> tour = new LinkedHashMap<>();
        tour.put("operationPlanId", operationPlanId.toString());
        java.math.BigDecimal pricePerStudent = java.math.BigDecimal.ZERO;
        java.math.BigDecimal pricePerTeacher = java.math.BigDecimal.ZERO;
        java.math.BigDecimal pricePerParent = java.math.BigDecimal.ZERO;
        int bookedStudents = 0;
        int bookedTeachers = 0;
        int bookedParents = 0;
        try {
            List<Map<String, Object>> rows = tourClosingJdbcRepository.findTourReportBaseInfo(operationPlanId);
            if (!rows.isEmpty()) {
                Map<String, Object> row = rows.get(0);
                tour.put("plannedDate", row.get("plannedDate"));
                tour.put("schoolName", row.get("schoolName"));
                tour.put("tourPackageName", row.get("tourPackageName"));
                tour.put("schoolRepName", row.get("schoolRepName"));
                tour.put("schoolRepTitle", row.get("schoolRepTitle"));
                tour.put("schoolRepPhone", row.get("schoolRepPhone"));
                tour.put("schoolRepEmail", row.get("schoolRepEmail"));
                int expected = row.get("expectedStudentCount") instanceof Number n ? n.intValue() : 0;
                int proposal = row.get("proposalStudentCount") instanceof Number n ? n.intValue() : 0;
                bookedStudents = Math.max(expected, proposal);
                bookedTeachers = row.get("proposalTeacherCount") instanceof Number n ? n.intValue() : 0;
                bookedParents = row.get("proposalParentCount") instanceof Number n ? n.intValue() : 0;
                if (row.get("pricePerStudent") instanceof java.math.BigDecimal price) {
                    pricePerStudent = price;
                }
                if (row.get("pricePerTeacher") instanceof java.math.BigDecimal price) {
                    pricePerTeacher = price;
                }
                if (row.get("pricePerParent") instanceof java.math.BigDecimal price) {
                    pricePerParent = price;
                }
            }
        } catch (RuntimeException ex) {
            log.warn("loadTourInfoForReport failed for {}: {}", operationPlanId, ex.getMessage());
        }

        int liveCount = countTourStudents(operationPlanId);
        int studentCount = Math.max(liveCount, bookedStudents);
        int teacherCount = bookedTeachers;
        int parentCount = bookedParents;
        List<Map<String, Object>> actualHeadcounts = loadActualHeadcounts(operationPlanId);
        if (!actualHeadcounts.isEmpty()) {
            int actualStudents = 0;
            int actualTeachers = 0;
            int actualParents = 0;
            for (Map<String, Object> row : actualHeadcounts) {
                actualStudents += numberOrZero(row.get("studentCount"));
                actualTeachers += numberOrZero(row.get("teacherCount"));
                actualParents += numberOrZero(row.get("parentCount"));
            }
            studentCount = actualStudents;
            teacherCount = actualTeachers;
            parentCount = actualParents;
            tour.put("actualHeadcounts", actualHeadcounts);
            tour.put("billingSource", "ACTUAL_HEADCOUNT");
        }
        tour.put("studentCount", studentCount);
        tour.put("teacherCount", teacherCount);
        tour.put("parentCount", parentCount);
        tour.put("pricePerStudent", pricePerStudent);
        tour.put("pricePerTeacher", pricePerTeacher);
        tour.put("pricePerParent", pricePerParent);
        java.math.BigDecimal total = ProposalMoney.expectedTotal(
                studentCount, pricePerStudent,
                teacherCount, pricePerTeacher,
                parentCount, pricePerParent);
        if (total.compareTo(java.math.BigDecimal.ZERO) > 0) {
            tour.put("totalAmount", total);
            tour.put("totalAmountDisplay", total.toPlainString());
        } else {
            tour.put("totalAmount", null);
            tour.put("totalAmountDisplay", null);
        }
        return tour;
    }

    private static int numberOrZero(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private List<Map<String, Object>> loadActualHeadcounts(UUID operationPlanId) {
        try {
            return actualHeadcountService.listSubmittedForPlan(operationPlanId);
        } catch (RuntimeException ex) {
            log.warn("loadActualHeadcounts failed for {}: {}", operationPlanId, ex.getMessage());
            return List.of();
        }
    }

    private List<Map<String, Object>> loadCheckpointsForReport(UUID operationPlanId) {
        return tourClosingJdbcRepository.findCheckpointsForReport(operationPlanId);
    }

    private List<Map<String, Object>> loadIncidentsForReport(UUID operationPlanId) {
        List<IncidentReport> reports = incidentReportRepository
                .findByTourInstanceIdOrderByCreatedAtDesc(operationPlanId);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (IncidentReport report : reports) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", report.getId() != null ? report.getId().toString() : null);
            row.put("title", report.getTitle());
            row.put("type", report.getIncidentType() != null ? report.getIncidentType().name() : null);
            row.put("severity", report.getSeverity() != null ? report.getSeverity().name() : null);
            row.put("status", report.getStatus() != null ? report.getStatus().name() : null);
            row.put("occurredAt", report.getIncidentTime() != null
                    ? report.getIncidentTime().toString()
                    : (report.getCreatedAt() != null ? report.getCreatedAt().toString() : null));
            row.put("locationText", report.getLocationText());
            row.put("description", report.getDescription());
            List<UUID> studentIds = deserializeAffectedStudentIds(report.getAffectedStudentIds());
            List<String> studentNames = incidentDisplayContextService
                    .resolveAffectedStudents(studentIds, report.getOperationalContextSnapshot())
                    .stream()
                    .map(ref -> ref.displayName() == null ? null : ref.displayName().trim())
                    .filter(StringUtils::hasText)
                    .toList();
            row.put("affectedStudentIds", studentIds.stream().map(UUID::toString).toList());
            row.put("affectedStudentNames", studentNames);
            row.put("affectedStudentsLabel", studentNames.isEmpty() ? null : String.join(", ", studentNames));

            UUID reporterId = report.getReporterId();
            row.put("reporterId", reporterId != null ? reporterId.toString() : null);
            row.put("reporterRole", report.getReporterRole() != null ? report.getReporterRole().name() : null);
            row.put("reporterName", incidentDisplayContextService.resolveReporterName(reporterId));

            UUID acknowledgedBy = report.getAcknowledgedBy();
            row.put("acknowledgedBy", acknowledgedBy != null ? acknowledgedBy.toString() : null);
            row.put("acknowledgedByName", acknowledgedBy != null
                    ? incidentDisplayContextService.resolveReporterName(acknowledgedBy)
                    : null);
            row.put("acknowledgedAt", report.getAcknowledgedAt() != null
                    ? report.getAcknowledgedAt().toString()
                    : null);

            UUID resolvedBy = report.getResolvedBy();
            row.put("resolvedBy", resolvedBy != null ? resolvedBy.toString() : null);
            row.put("resolvedByName", resolvedBy != null
                    ? incidentDisplayContextService.resolveReporterName(resolvedBy)
                    : null);
            row.put("resolvedAt", report.getResolvedAt() != null
                    ? report.getResolvedAt().toString()
                    : null);
            row.put("resolutionNote", report.getResolutionNote());

            List<IncidentEvidenceItem> evidences = report.getEvidences() != null
                    ? report.getEvidences()
                    : List.of();
            row.put("evidenceCount", evidences.size());
            row.put("evidencesSummary", evidences.stream().map(this::toEvidenceSummary).toList());
            row.put("latitude", report.getLatitude());
            row.put("longitude", report.getLongitude());
            row.put("offlineCreated", report.isOfflineCreated());
            rows.add(row);
        }
        return rows;
    }

    private Map<String, Object> toEvidenceSummary(IncidentEvidenceItem item) {
        Map<String, Object> summary = new LinkedHashMap<>();
        String caption = null;
        if (StringUtils.hasText(item.getDescription())) {
            caption = item.getDescription().trim();
        } else if (StringUtils.hasText(item.getNoteContent())) {
            caption = item.getNoteContent().trim();
        } else if (item.getEvidenceType() != null) {
            caption = item.getEvidenceType().name();
        }
        summary.put("caption", caption);
        summary.put("fileName", caption);
        summary.put("contentType", item.getEvidenceType() != null ? item.getEvidenceType().name() : null);
        return summary;
    }

    @SuppressWarnings("unchecked")
    private List<UUID> deserializeAffectedStudentIds(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            List<String> raw = JSON.readValue(json, List.class);
            if (raw == null || raw.isEmpty()) {
                return List.of();
            }
            List<UUID> ids = new ArrayList<>(raw.size());
            for (String value : raw) {
                if (!StringUtils.hasText(value)) {
                    continue;
                }
                try {
                    ids.add(UUID.fromString(value.trim()));
                } catch (IllegalArgumentException ignored) {
                    // skip malformed id
                }
            }
            return ids;
        } catch (Exception ex) {
            return List.of();
        }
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
     * Phase C (BR-107) — SchoolRep / Parent / Teacher append feedback JSON.
     * Does not change plan status. Role is taken from JWT only; one entry per account
     * (re-submit updates the same row).
     */
    @Transactional
    public TourClosingChecklistResponse submitFeedback(
            UUID operationPlanId, UUID actorAccountId, String jwtRole, SubmitFeedbackRequest request) {
        assertPlanCompleted(operationPlanId);
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);

        String role = normalizeFeedbackRole(null, jwtRole);
        if (!isAllowedFeedbackRole(role)) {
            throw new AppException("CLS-014",
                    "Feedback actorRole must be SCHOOL_REPRESENTATIVE, PARENT, or TEACHER",
                    HttpStatus.BAD_REQUEST);
        }
        if (request == null || request.rating() == null) {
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
        String accountKey = actorAccountId.toString();
        feedbacks.removeIf(existing -> accountKey.equals(String.valueOf(existing.get("submittedByAccountId")))
                && role.equals(String.valueOf(existing.get("actorRole"))));
        feedbacks.add(entry);

        return TourClosingChecklistResponse.from(checklistRepository.save(checklist));
    }

    private static boolean isAllowedFeedbackRole(String role) {
        return "SCHOOL_REPRESENTATIVE".equals(role)
                || "PARENT".equals(role)
                || "TEACHER".equals(role)
                || "HOMEROOM_TEACHER".equals(role);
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
        String fromJwt = jwtRole != null ? jwtRole.trim().toUpperCase(Locale.ROOT) : "";
        if (StringUtils.hasText(fromJwt)) {
            return fromJwt;
        }
        String fromRequest = requested != null ? requested.trim().toUpperCase(Locale.ROOT) : "";
        return fromRequest;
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

        // Guard phải chạy cho cả bản ghi đã tồn tại: nếu chỉ chặn lúc tạo thì một checklist cũ
        // (kế hoạch từng IN_PROGRESS rồi quay lại PLANNING) vẫn mở được và hiện trạng thái
        // IN_PROGRESS cho một tour chưa khởi hành.
        if (plan.getStatus() != OperationPlanStatus.IN_PROGRESS
                && plan.getStatus() != OperationPlanStatus.COMPLETED) {
            throw new AppException("CLS-007",
                    "Checklist đóng tour chỉ khả dụng khi kế hoạch đang thực hiện (IN_PROGRESS) hoặc đã hoàn tất (COMPLETED)",
                    HttpStatus.CONFLICT);
        }

        return checklistRepository.findByOperationPlanId(operationPlanId)
                .orElseGet(() -> {
                    TourClosingChecklist created = new TourClosingChecklist();
                    created.setOperationPlanId(operationPlanId);
                    created.setStatus(TourClosingStatus.IN_PROGRESS);
                    ClosingGates gates = ClosingGates.template();
                    ensureHandoverVehiclesSeeded(operationPlanId, gates.getHandover());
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
        Map<UUID, OperationVehicle> byId = vehicles.stream()
                .collect(Collectors.toMap(OperationVehicle::getId, v -> v, (a, b) -> a, LinkedHashMap::new));

        Set<UUID> existing = handover.getByVehicle().stream()
                .map(ClosingGates.HandoverVehicleEntry::getOperationVehicleId)
                .collect(Collectors.toSet());

        for (ClosingGates.HandoverVehicleEntry entry : handover.getByVehicle()) {
            applyVehicleDisplay(entry, byId.get(entry.getOperationVehicleId()));
            // Legacy confirms (before confirmedSource) were often manual taps — do not treat as DROPOFF.
            if (entry.isConfirmed() && !StringUtils.hasText(entry.getConfirmedSource())) {
                entry.setConfirmed(false);
                entry.setConfirmedAt(null);
                entry.setConfirmedBy(null);
                entry.setConfirmedSource(null);
            }
        }

        for (OperationVehicle vehicle : vehicles) {
            if (existing.contains(vehicle.getId())) {
                continue;
            }
            ClosingGates.HandoverVehicleEntry entry = new ClosingGates.HandoverVehicleEntry();
            entry.setOperationVehicleId(vehicle.getId());
            entry.setConfirmed(false);
            applyVehicleDisplay(entry, vehicle);
            handover.getByVehicle().add(entry);
        }
        handover.recomputeOk();
    }

    private OperationVehicle findVehicle(UUID operationPlanId, UUID operationVehicleId) {
        return operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(operationPlanId).stream()
                .filter(v -> operationVehicleId.equals(v.getId()))
                .findFirst()
                .orElse(null);
    }

    private static void applyVehicleDisplay(
            ClosingGates.HandoverVehicleEntry entry, OperationVehicle vehicle) {
        if (vehicle == null) {
            if (!StringUtils.hasText(entry.getLabel())) {
                entry.setLabel("Xe");
            }
            return;
        }
        if (StringUtils.hasText(vehicle.getPlateNumber())) {
            entry.setPlateNumber(vehicle.getPlateNumber().trim());
        }
        entry.setLabel(resolveVehicleLabel(vehicle));
    }

    /** Display e.g. {@code Xe số 01: 30K-901.44} when both name and plate exist. */
    private static String resolveVehicleLabel(OperationVehicle vehicle) {
        String name = StringUtils.hasText(vehicle.getExternalLabel())
                ? vehicle.getExternalLabel().trim()
                : null;
        String plate = StringUtils.hasText(vehicle.getPlateNumber())
                ? vehicle.getPlateNumber().trim()
                : null;
        if (name != null && plate != null) {
            if (name.contains(plate)) {
                return name;
            }
            return name + ": " + plate;
        }
        if (name != null) {
            return name;
        }
        if (plate != null) {
            return plate;
        }
        if (StringUtils.hasText(vehicle.getVehicleType())) {
            return vehicle.getVehicleType();
        }
        return "Xe";
    }

    private UUID loadSessionTourId(UUID sessionId) {
        List<UUID> rows = tourClosingJdbcRepository.findSessionTourIds(sessionId);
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
}
