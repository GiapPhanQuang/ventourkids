package com.ventourkids.features.tourclosing.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.dto.AttendanceSessionResultsResponse;
import com.ventourkids.features.attendance.service.AttendanceSessionService;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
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
import com.ventourkids.features.tracking.service.DeviceQrCodeService;
import com.ventourkids.features.tracking.service.TrackerAssignmentService;
import com.ventourkids.management.operationplan.dto.OperationPlanDetailResponse;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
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

    private static final Logger log = LoggerFactory.getLogger(TourClosingService.class);

    private static final Set<IncidentStatus> BLOCKING_INCIDENT_STATUSES = EnumSet.of(
            IncidentStatus.OPEN,
            IncidentStatus.ACKNOWLEDGED,
            IncidentStatus.ESCALATED);

    private final TourClosingChecklistRepository checklistRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final OperationVehicleRepository operationVehicleRepository;
    private final OperationVehicleRosterRepository operationVehicleRosters;
    private final AttendanceSessionService attendanceSessionService;
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TrackerAssignmentService trackerAssignmentService;
    private final GpsDeviceRepository gpsDeviceRepository;
    private final DeviceQrCodeService deviceQrCodeService;
    private final IncidentReportRepository incidentReportRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final OperationPlanService operationPlanService;
    private final ClosingReportExportService closingReportExportService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectProvider<TourClosingService> self;

    public TourClosingService(
            TourClosingChecklistRepository checklistRepository,
            OperationPlanRepository operationPlanRepository,
            OperationVehicleRepository operationVehicleRepository,
            OperationVehicleRosterRepository operationVehicleRosters,
            AttendanceSessionService attendanceSessionService,
            TrackerAssignmentRepository trackerAssignmentRepository,
            TrackerAssignmentService trackerAssignmentService,
            GpsDeviceRepository gpsDeviceRepository,
            DeviceQrCodeService deviceQrCodeService,
            IncidentReportRepository incidentReportRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            OperationPlanService operationPlanService,
            ClosingReportExportService closingReportExportService,
            JdbcTemplate jdbcTemplate,
            ObjectProvider<TourClosingService> self) {
        this.checklistRepository = checklistRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.operationVehicleRepository = operationVehicleRepository;
        this.operationVehicleRosters = operationVehicleRosters;
        this.attendanceSessionService = attendanceSessionService;
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.trackerAssignmentService = trackerAssignmentService;
        this.gpsDeviceRepository = gpsDeviceRepository;
        this.deviceQrCodeService = deviceQrCodeService;
        this.incidentReportRepository = incidentReportRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.operationPlanService = operationPlanService;
        this.closingReportExportService = closingReportExportService;
        this.jdbcTemplate = jdbcTemplate;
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
            ensureDevicesSeeded(operationPlanId, checklist.getGates().getDevices());
            refreshReadyStatus(checklist);
            checklist = checklistRepository.save(checklist);
            // Defer REQUIRES_NEW auto-complete until after this TX releases its pool connection.
            scheduleAutoComplete(operationPlanId, actorAccountId);
            // Response may still be pre-complete; client refreshes after COMPLETED.
        } else if (checklist.getReportSnapshot() != null && !checklist.getReportSnapshot().isEmpty()) {
            // Do not enrich inside this request TX — remote JDBC storms hold the only pool slots.
            // Snapshot is refreshed on Word export / report generation.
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

    @Transactional
    public TourClosingChecklistResponse confirmHandover(
            UUID operationPlanId, UUID actorAccountId, ConfirmHandoverRequest request) {
        return confirmHandover(operationPlanId, actorAccountId, true, request);
    }

    @Transactional
    public TourClosingChecklistResponse confirmHandover(
            UUID operationPlanId, UUID actorAccountId, boolean actorIsManagerOrAdmin,
            ConfirmHandoverRequest request) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        assertMutable(checklist);
        requireVehicleClosingEligible(operationPlanId, request.operationVehicleId());
        requireGuideOwnsVehicleUnlessManager(operationPlanId, request.operationVehicleId(), actorAccountId,
                actorIsManagerOrAdmin);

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
        entry.setConfirmedSource("MANUAL");
        handover.recomputeOk();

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
        scheduleAutoComplete(operationPlanId, actorAccountId);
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
        try {
            return jdbcTemplate.query("""
                    SELECT DISTINCT ON (vj.operation_vehicle_id)
                           vj.operation_vehicle_id AS operation_vehicle_id,
                           oc.id AS dropoff_checkpoint_id,
                           oce.actor_account_id AS actor_account_id,
                           oce.occurred_at AS occurred_at
                    FROM operation_checkpoint_events oce
                    JOIN vehicle_journeys vj ON vj.id = oce.journey_id
                    JOIN operation_checkpoints oc ON oc.id = oce.checkpoint_id
                    WHERE vj.operation_plan_id = ?
                      AND oc.operation_plan_id = ?
                      AND UPPER(TRIM(oc.kind)) = 'DROPOFF'
                      AND UPPER(TRIM(oce.event_type)) = 'DEPARTURE'
                    ORDER BY vj.operation_vehicle_id, oce.occurred_at DESC
                    """,
                    (rs, rowNum) -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("operationVehicleId", rs.getObject("operation_vehicle_id", UUID.class));
                        row.put("dropoffCheckpointId", rs.getObject("dropoff_checkpoint_id", UUID.class));
                        row.put("actorAccountId", rs.getObject("actor_account_id", UUID.class));
                        java.sql.Timestamp ts = rs.getTimestamp("occurred_at");
                        row.put("occurredAt", ts != null ? ts.toInstant() : null);
                        return row;
                    },
                    operationPlanId,
                    operationPlanId);
        } catch (RuntimeException ex) {
            return List.of();
        }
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
            List<Map<String, Object>> sessions = jdbcTemplate.queryForList("""
                    SELECT DISTINCT ON (ov.id)
                           s.id AS session_id
                    FROM operation_vehicles ov
                    JOIN attendance_sessions s
                      ON s.tour_id = ov.operation_plan_id
                     AND s.operation_vehicle_id = ov.id
                     AND s.status = 'CLOSED'
                    JOIN operation_checkpoints oc
                      ON oc.id = s.operation_checkpoint_id
                     AND UPPER(TRIM(oc.kind)) = 'DROPOFF'
                    WHERE ov.operation_plan_id = ?
                    ORDER BY ov.id, s.closed_at DESC NULLS LAST, s.started_at DESC
                    """,
                    operationPlanId);
            if (sessions.isEmpty()) {
                return out;
            }
            out.put("sessionCount", sessions.size());
            out.put("sessionId", sessions.get(0).get("session_id"));

            List<Object> ids = sessions.stream().map(r -> r.get("session_id")).toList();
            String placeholders = ids.stream().map(id -> "?").collect(Collectors.joining(","));
            List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                    SELECT LOWER(COALESCE(final_status, 'pending')) AS status,
                           COUNT(*)::int AS count
                    FROM attendance_records
                    WHERE session_id IN (%s)
                    GROUP BY LOWER(COALESCE(final_status, 'pending'))
                    """.formatted(placeholders),
                    ids.toArray());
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
        int roster = countActiveRosterStudents(operationPlanId);
        int assigned = countAssignedVehicleRosterStudents(operationPlanId);
        int bookingExpected = 0;
        int proposalStudents = 0;
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                    SELECT COALESCE(b.expected_student_count, 0) AS expected_count,
                           COALESCE(bv.number_of_students, 0) AS proposal_count
                    FROM operation_plans op
                    LEFT JOIN bookings b ON b.id = op.booking_id
                    LEFT JOIN LATERAL (
                        SELECT v.number_of_students
                        FROM booking_versions v
                        WHERE v.booking_id = b.id
                        ORDER BY CASE WHEN UPPER(TRIM(v.status::text)) = 'ACCEPTED' THEN 0 ELSE 1 END,
                                 v.version_no DESC NULLS LAST
                        LIMIT 1
                    ) bv ON true
                    WHERE op.id = ?
                    LIMIT 1
                    """,
                    operationPlanId);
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

    private int countActiveRosterStudents(UUID operationPlanId) {
        try {
            Integer count = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*)::int
                    FROM booking_roster_students
                    WHERE operation_plan_id = ?
                      AND UPPER(COALESCE(roster_status, 'ACTIVE')) = 'ACTIVE'
                    """,
                    Integer.class,
                    operationPlanId);
            return count != null ? count : 0;
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    private int countAssignedVehicleRosterStudents(UUID operationPlanId) {
        try {
            Integer count = jdbcTemplate.queryForObject("""
                    SELECT COUNT(DISTINCT ovr.roster_student_id)::int
                    FROM operation_vehicle_rosters ovr
                    WHERE ovr.operation_plan_id = ?
                      AND ovr.active = true
                    """,
                    Integer.class,
                    operationPlanId);
            return count != null ? count : 0;
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    /**
     * One latest CLOSED attendance session per vehicle — prefer DROPOFF, else any closed session.
     */
    private List<UUID> findClosedDropoffSessionsTourWide(UUID operationPlanId) {
        try {
            if (hasAttendanceSessionVehicleColumn()) {
                List<UUID> perVehicle = jdbcTemplate.query("""
                        SELECT DISTINCT ON (ov.id)
                               s.id AS session_id
                        FROM operation_vehicles ov
                        JOIN attendance_sessions s
                          ON s.tour_id = ov.operation_plan_id
                         AND s.operation_vehicle_id = ov.id
                         AND s.status = 'CLOSED'
                        LEFT JOIN operation_checkpoints oc
                          ON oc.id = s.operation_checkpoint_id
                        WHERE ov.operation_plan_id = ?
                        ORDER BY ov.id,
                                 CASE WHEN UPPER(TRIM(COALESCE(oc.kind, ''))) = 'DROPOFF' THEN 0 ELSE 1 END,
                                 s.closed_at DESC NULLS LAST,
                                 s.started_at DESC
                        """,
                        (rs, rowNum) -> rs.getObject("session_id", UUID.class),
                        operationPlanId);
                if (!CollectionUtils.isEmpty(perVehicle)) {
                    return perVehicle;
                }
                return jdbcTemplate.query("""
                        SELECT DISTINCT ON (COALESCE(s.operation_vehicle_id::text, s.id::text))
                               s.id AS session_id
                        FROM attendance_sessions s
                        JOIN operation_checkpoints oc ON oc.id = s.operation_checkpoint_id
                        WHERE s.tour_id = ?
                          AND s.status = 'CLOSED'
                          AND UPPER(TRIM(oc.kind)) = 'DROPOFF'
                        ORDER BY COALESCE(s.operation_vehicle_id::text, s.id::text),
                                 s.closed_at DESC NULLS LAST,
                                 s.started_at DESC
                        """,
                        (rs, rowNum) -> rs.getObject("session_id", UUID.class),
                        operationPlanId);
            }
            return jdbcTemplate.query("""
                    SELECT s.id AS session_id
                    FROM attendance_sessions s
                    JOIN operation_checkpoints oc ON oc.id = s.operation_checkpoint_id
                    WHERE s.tour_id = ?
                      AND s.status = 'CLOSED'
                      AND UPPER(TRIM(oc.kind)) = 'DROPOFF'
                    ORDER BY s.closed_at DESC NULLS LAST, s.started_at DESC
                    """,
                    (rs, rowNum) -> rs.getObject("session_id", UUID.class),
                    operationPlanId);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    private boolean hasAttendanceSessionVehicleColumn() {
        try {
            Boolean exists = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                      SELECT 1 FROM information_schema.columns
                      WHERE table_schema = 'public'
                        AND table_name = 'attendance_sessions'
                        AND column_name = 'operation_vehicle_id'
                    )
                    """,
                    Boolean.class);
            return Boolean.TRUE.equals(exists);
        } catch (RuntimeException ex) {
            return true;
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
        // Prefer summing each vehicle session — students are partitioned by vehicle.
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
            String placeholders = sessionIds.stream().map(id -> "?").collect(Collectors.joining(","));
            Object[] args = sessionIds.toArray();
            String rosterCol = hasAttendanceRosterStudentColumn() ? "roster_student_id" : "student_id";
            List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                    SELECT LOWER(COALESCE(final_status, 'pending')) AS status,
                           COUNT(DISTINCT %1$s)::int AS count
                    FROM attendance_records
                    WHERE session_id IN (%2$s)
                    GROUP BY LOWER(COALESCE(final_status, 'pending'))
                    """.formatted(rosterCol, placeholders),
                    args);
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

    private boolean hasAttendanceRosterStudentColumn() {
        try {
            Boolean exists = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                      SELECT 1 FROM information_schema.columns
                      WHERE table_schema = 'public'
                        AND table_name = 'attendance_records'
                        AND column_name = 'roster_student_id'
                    )
                    """,
                    Boolean.class);
            return Boolean.TRUE.equals(exists);
        } catch (RuntimeException ex) {
            return true;
        }
    }

    @Transactional
    public TourClosingChecklistResponse returnDevices(
            UUID operationPlanId, UUID actorAccountId, ReturnDevicesRequest request) {
        return returnDevices(operationPlanId, actorAccountId, true, request);
    }

    /** A vehicle may hand over students or return its GPS only after its own required attendance and DROPOFF close. */
    private void requireVehicleClosingEligible(UUID operationPlanId, UUID operationVehicleId) {
        if (findVehicle(operationPlanId, operationVehicleId) == null) {
            throw new AppException("CLS-004", "Xe không thuộc kế hoạch vận hành này", HttpStatus.BAD_REQUEST);
        }
        List<UUID> incompleteItems = jdbcTemplate.query("""
                SELECT i.id
                FROM operation_plan_items i
                WHERE i.operation_plan_id = ?
                  AND i.item_kind = 'ATTENDANCE'
                  AND i.required = true
                  AND (i.operation_vehicle_id IS NULL OR i.operation_vehicle_id = ?)
                  AND NOT EXISTS (
                      SELECT 1 FROM attendance_sessions s
                      WHERE s.operation_plan_item_id = i.id
                        AND s.operation_vehicle_id = ?
                        AND s.status = 'CLOSED'
                  )
                """, (rs, rowNum) -> rs.getObject(1, UUID.class),
                operationPlanId, operationVehicleId, operationVehicleId);
        if (!incompleteItems.isEmpty()) {
            throw new AppException("CLS_VEHICLE_REQUIRED_ATTENDANCE_INCOMPLETE",
                    "Xe vẫn còn điểm danh bắt buộc chưa hoàn tất: " + incompleteItems, HttpStatus.CONFLICT);
        }
        Boolean dropoffClosed = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM attendance_sessions s
                    JOIN operation_checkpoints c ON c.id = s.operation_checkpoint_id
                    WHERE s.tour_id = ?
                      AND s.operation_vehicle_id = ?
                      AND s.status = 'CLOSED'
                      AND UPPER(TRIM(c.kind)) = 'DROPOFF'
                )
                """, Boolean.class, operationPlanId, operationVehicleId);
        if (!Boolean.TRUE.equals(dropoffClosed)) {
            throw new AppException("CLS_VEHICLE_DROPOFF_INCOMPLETE",
                    "Xe phải hoàn tất điểm danh trả khách trước khi bàn giao học sinh hoặc thu hồi GPS",
                    HttpStatus.CONFLICT);
        }
    }

    private void requireGuideOwnsVehicleUnlessManager(UUID operationPlanId, UUID operationVehicleId,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        if (actorIsManagerOrAdmin) {
            return;
        }
        UUID guideProfileId = tourGuideProfileRepository.findByAccount_Id(actorAccountId)
                .map(profile -> profile.getId())
                .orElseThrow(() -> new AppException("CLS_VEHICLE_ACTION_FORBIDDEN",
                        "Chỉ HDV được phân công cho xe này hoặc quản lý/quản trị viên mới được thực hiện thao tác",
                        HttpStatus.FORBIDDEN));
        OperationVehicle vehicle = findVehicle(operationPlanId, operationVehicleId);
        if (vehicle == null || !guideProfileId.equals(vehicle.getTourGuideProfileId())) {
            throw new AppException("CLS_VEHICLE_ACTION_FORBIDDEN",
                    "HDV chỉ được bàn giao học sinh hoặc thu hồi GPS của xe được phân công", HttpStatus.FORBIDDEN);
        }
    }

    @Transactional
    public TourClosingChecklistResponse returnDevices(
            UUID operationPlanId, UUID actorAccountId, boolean actorIsManagerOrAdmin,
            ReturnDevicesRequest request) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        assertMutable(checklist);

        List<TrackerAssignment> active = trackerAssignmentRepository
                .findByOperationPlanIdAndActiveTrue(operationPlanId);
        ClosingGates.DevicesGate devices = checklist.getGates().getDevices();
        ensureDevicesSeeded(operationPlanId, devices, active);

        Set<UUID> requestedAssignmentIds = request.assignmentIds() == null
                ? Set.of()
                : request.assignmentIds().stream().filter(Objects::nonNull).collect(Collectors.toSet());
        Set<String> requestedCodes = normalizeCodes(request.deviceCodes());
        String returnedSource = "MANUAL";

        if (StringUtils.hasText(request.qrPayload())) {
            GpsDevice scanned = deviceQrCodeService.resolveFromScan(request.qrPayload())
                    .orElseThrow(() -> new AppException("CLS-015",
                            "Mã QR thiết bị không hợp lệ hoặc không nhận diện được", HttpStatus.BAD_REQUEST));
            String code = scanned.getDeviceCode() != null
                    ? scanned.getDeviceCode().trim().toUpperCase(Locale.ROOT)
                    : "";
            if (!StringUtils.hasText(code) || !isExpectedDeviceCode(devices, code)) {
                throw new AppException("CLS-016",
                        "Thiết bị quét không thuộc tour này", HttpStatus.BAD_REQUEST);
            }
            requestedCodes = new LinkedHashSet<>(requestedCodes);
            requestedCodes.add(code);
            returnedSource = "QR";
        }

        if (requestedAssignmentIds.isEmpty() && requestedCodes.isEmpty()) {
            throw new AppException("CLS-005",
                    "qrPayload, assignmentIds hoặc deviceCodes bắt buộc", HttpStatus.BAD_REQUEST);
        }

        Set<String> returned = new LinkedHashSet<>(normalizeCodes(devices.getReturnedCodes()));
        Set<UUID> returnedIds = new LinkedHashSet<>(devices.getReturnedAssignmentIds());
        Instant now = Instant.now();
        boolean matchedAny = false;

        for (TrackerAssignment assignment : active) {
            String code = gpsDeviceRepository.findById(assignment.getDeviceId())
                    .map(GpsDevice::getDeviceCode)
                    .orElse("");
            String normalized = StringUtils.hasText(code)
                    ? code.trim().toUpperCase(Locale.ROOT)
                    : "";
            boolean match = requestedAssignmentIds.contains(assignment.getId())
                    || (StringUtils.hasText(normalized) && requestedCodes.contains(normalized));
            if (!match) {
                continue;
            }
            if ("TOUR_GUIDE_BACKUP".equals(assignment.getTargetType())) {
                UUID guideProfileId = tourGuideProfileRepository.findByAccount_Id(actorAccountId)
                        .map(p -> p.getId()).orElse(null);
                if (!actorIsManagerOrAdmin && !Objects.equals(guideProfileId, assignment.getTargetId())) {
                    throw new AppException("CLS_BACKUP_CUSTODY_FORBIDDEN",
                            "HDV chỉ được thu hồi GPS dự phòng đã bàn giao cho mình", HttpStatus.FORBIDDEN);
                }
            } else {
                UUID responsibleVehicleId = resolveAssignmentVehicleId(operationPlanId, assignment);
                if (responsibleVehicleId == null) {
                    throw new AppException("CLS_DEVICE_VEHICLE_REQUIRED",
                            "GPS phải được gán cho xe hoặc cho học sinh đang được xếp vào một xe",
                            HttpStatus.CONFLICT);
                }
                requireVehicleClosingEligible(operationPlanId, responsibleVehicleId);
                requireGuideOwnsVehicleUnlessManager(operationPlanId, responsibleVehicleId, actorAccountId,
                        actorIsManagerOrAdmin);
            }
            matchedAny = true;
            trackerAssignmentService.unassignTracker(assignment.getId());
            returnedIds.add(assignment.getId());
            if (StringUtils.hasText(normalized)) {
                returned.add(normalized);
            }
            markDeviceEntryReturned(devices, assignment.getId(), normalized, returnedSource, now, actorAccountId);
        }

        for (String code : requestedCodes) {
            if (!isExpectedDeviceCode(devices, code)) {
                throw new AppException("CLS-016",
                        "Mã thiết bị " + code + " không thuộc tour này", HttpStatus.BAD_REQUEST);
            }
            ClosingGates.DeviceReturnEntry entry = findDeviceEntryByCode(devices, code);
            if (entry != null && !entry.isReturned()) {
                if (entry.getOperationVehicleId() == null) {
                    throw new AppException("CLS_DEVICE_VEHICLE_REQUIRED",
                            "Chỉ có thể thu hồi GPS gắn với xe hoặc học sinh đã được xếp xe", HttpStatus.CONFLICT);
                }
                requireVehicleClosingEligible(operationPlanId, entry.getOperationVehicleId());
                requireGuideOwnsVehicleUnlessManager(operationPlanId, entry.getOperationVehicleId(), actorAccountId,
                        actorIsManagerOrAdmin);
                matchedAny = true;
                entry.setReturned(true);
                entry.setReturnedAt(now);
                entry.setReturnedBy(actorAccountId);
                entry.setReturnedSource(returnedSource);
            }
            returned.add(code);
        }

        if (!matchedAny && !requestedCodes.isEmpty()) {
            // Codes already returned earlier — still refresh gate.
            matchedAny = requestedCodes.stream().anyMatch(c ->
                    findDeviceEntryByCode(devices, c) != null);
        }
        if (!matchedAny && requestedAssignmentIds.isEmpty()) {
            throw new AppException("CLS-016",
                    "Không khớp thiết bị nào của tour", HttpStatus.BAD_REQUEST);
        }

        devices.setExpectedCodes(collectExpectedDeviceCodes(operationPlanId,
                trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId)));
        devices.setReturnedCodes(new ArrayList<>(returned));
        devices.setReturnedAssignmentIds(new ArrayList<>(returnedIds));
        syncReturnedFlagsFromCodes(devices);
        devices.recomputeOk();
        if (devices.isOk()) {
            devices.setInspectedBy(actorAccountId);
            devices.setInspectedAt(now);
        }

        refreshReadyStatus(checklist);
        TourClosingChecklist saved = checklistRepository.save(checklist);
        scheduleAutoComplete(operationPlanId, actorAccountId);
        return TourClosingChecklistResponse.from(
                checklistRepository.findByOperationPlanId(operationPlanId).orElse(saved));
    }

    @Transactional
    public TourClosingChecklistResponse inspectDevices(UUID operationPlanId, UUID actorAccountId) {
        TourClosingChecklist checklist = loadOrCreate(operationPlanId);
        assertMutable(checklist);

        List<TrackerAssignment> stillActive = trackerAssignmentRepository
                .findByOperationPlanIdAndActiveTrue(operationPlanId);
        ClosingGates.DevicesGate devices = checklist.getGates().getDevices();
        ensureDevicesSeeded(operationPlanId, devices, stillActive);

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
        syncReturnedFlagsFromCodes(devices);
        if (ok) {
            for (ClosingGates.DeviceReturnEntry entry : devices.getByDevice()) {
                if (!entry.isReturned()) {
                    entry.setReturned(true);
                    entry.setReturnedAt(Instant.now());
                    entry.setReturnedBy(actorAccountId);
                    if (!StringUtils.hasText(entry.getReturnedSource())) {
                        entry.setReturnedSource("MANUAL");
                    }
                }
            }
        }
        devices.setOk(ok);
        devices.setInspectedBy(actorAccountId);
        devices.setInspectedAt(Instant.now());

        refreshReadyStatus(checklist);
        TourClosingChecklist saved = checklistRepository.save(checklist);
        scheduleAutoComplete(operationPlanId, actorAccountId);
        return TourClosingChecklistResponse.from(
                checklistRepository.findByOperationPlanId(operationPlanId).orElse(saved));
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
        enrichReportSnapshot(checklist);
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
        // Always publish tour-wide attendance (all roster students), not a single vehicle session.
        ClosingGates.FinalAttendanceGate finalGate = checklist.getGates().getFinalAttendance();
        applyTourWideFinalAttendanceCounts(finalGate, operationPlanId);
        snapshot.put("finalAttendance", gateToMap(finalGate));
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
    }

    private Map<String, Object> loadTourInfoForReport(UUID operationPlanId) {
        Map<String, Object> tour = new LinkedHashMap<>();
        tour.put("operationPlanId", operationPlanId.toString());
        java.math.BigDecimal pricePerStudent = null;
        int bookedStudents = 0;
        try {
            List<Map<String, Object>> rows = jdbcTemplate.query("""
                    SELECT op.planned_date::text AS planned_date,
                           s.name AS school_name,
                           tp.name AS package_name,
                           srp.full_name AS school_rep_name,
                           srp.position_title AS school_rep_title,
                           srp.contact_phone AS school_rep_phone,
                           srp.contact_email AS school_rep_email,
                           COALESCE(b.expected_student_count, 0) AS expected_student_count,
                           bv.number_of_students AS proposal_student_count,
                           bv.price_per_student AS price_per_student
                    FROM operation_plans op
                    LEFT JOIN bookings b ON b.id = op.booking_id
                    LEFT JOIN schools s ON s.id = b.school_id
                    LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                    LEFT JOIN user_profiles srp
                           ON srp.id = b.school_representative_profile_id
                          AND srp.role_type = 'SCHOOL_REP'
                    LEFT JOIN LATERAL (
                        SELECT v.number_of_students, v.price_per_student
                        FROM booking_versions v
                        WHERE v.booking_id = b.id
                        ORDER BY CASE WHEN UPPER(TRIM(v.status::text)) = 'ACCEPTED' THEN 0 ELSE 1 END,
                                 v.version_no DESC NULLS LAST,
                                 v.created_at DESC NULLS LAST
                        LIMIT 1
                    ) bv ON true
                    WHERE op.id = ?
                    LIMIT 1
                    """,
                    (rs, rowNum) -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("plannedDate", rs.getString("planned_date"));
                        row.put("schoolName", rs.getString("school_name"));
                        row.put("tourPackageName", rs.getString("package_name"));
                        row.put("schoolRepName", rs.getString("school_rep_name"));
                        row.put("schoolRepTitle", rs.getString("school_rep_title"));
                        row.put("schoolRepPhone", rs.getString("school_rep_phone"));
                        row.put("schoolRepEmail", rs.getString("school_rep_email"));
                        row.put("expectedStudentCount", rs.getInt("expected_student_count"));
                        int proposal = rs.getInt("proposal_student_count");
                        if (rs.wasNull()) {
                            proposal = 0;
                        }
                        row.put("proposalStudentCount", proposal);
                        java.math.BigDecimal price = rs.getBigDecimal("price_per_student");
                        row.put("pricePerStudent", price);
                        return row;
                    },
                    operationPlanId);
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
                if (row.get("pricePerStudent") instanceof java.math.BigDecimal price) {
                    pricePerStudent = price;
                }
            }
        } catch (RuntimeException ex) {
            log.warn("loadTourInfoForReport failed for {}: {}", operationPlanId, ex.getMessage());
        }

        int liveCount = countTourStudents(operationPlanId);
        int studentCount = Math.max(liveCount, bookedStudents);
        tour.put("studentCount", studentCount);
        if (pricePerStudent != null && studentCount > 0) {
            // Store as plain number so JSON/UI formatMoney works reliably.
            java.math.BigDecimal total = pricePerStudent.multiply(java.math.BigDecimal.valueOf(studentCount));
            tour.put("totalAmount", total);
            tour.put("totalAmountDisplay", total.toPlainString());
            tour.put("pricePerStudent", pricePerStudent);
        } else {
            tour.put("totalAmount", null);
            tour.put("totalAmountDisplay", null);
        }
        return tour;
    }

    private List<Map<String, Object>> loadCheckpointsForReport(UUID operationPlanId) {
        try {
            return jdbcTemplate.query("""
                    SELECT oc.id::text AS id,
                           oc.sort_order AS sort_order,
                           oc.kind AS kind,
                           oc.name AS name,
                           oc.planned_start AS planned_start,
                           MIN(CASE
                                   WHEN UPPER(TRIM(oce.event_type)) = 'ARRIVAL'
                                       THEN oce.occurred_at
                               END) AS arrived_at,
                           MIN(CASE
                                   WHEN UPPER(TRIM(oce.event_type)) = 'DEPARTURE'
                                       THEN oce.occurred_at
                               END) AS confirmed_at,
                           COUNT(DISTINCT CASE
                                              WHEN UPPER(TRIM(oce.event_type)) = 'DEPARTURE'
                                                  THEN vj.operation_vehicle_id
                               END) AS vehicles_confirmed
                    FROM operation_checkpoints oc
                    LEFT JOIN operation_checkpoint_events oce
                           ON oce.checkpoint_id = oc.id
                    LEFT JOIN vehicle_journeys vj
                           ON vj.id = oce.journey_id
                          AND vj.operation_plan_id = oc.operation_plan_id
                    WHERE oc.operation_plan_id = ?
                    GROUP BY oc.id, oc.sort_order, oc.kind, oc.name, oc.planned_start
                    ORDER BY oc.sort_order ASC, oc.name ASC
                    """,
                    (rs, rowNum) -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("id", rs.getString("id"));
                        row.put("sortOrder", rs.getInt("sort_order"));
                        row.put("kind", rs.getString("kind"));
                        row.put("name", rs.getString("name"));
                        java.sql.Timestamp planned = rs.getTimestamp("planned_start");
                        row.put("plannedStart", planned != null ? planned.toInstant().toString() : null);
                        java.sql.Timestamp arrived = rs.getTimestamp("arrived_at");
                        row.put("arrivedAt", arrived != null ? arrived.toInstant().toString() : null);
                        java.sql.Timestamp confirmed = rs.getTimestamp("confirmed_at");
                        row.put("confirmedAt", confirmed != null ? confirmed.toInstant().toString() : null);
                        if (arrived != null && confirmed != null) {
                            row.put("dwellMinutes", java.time.Duration.between(
                                    arrived.toInstant(), confirmed.toInstant()).toMinutes());
                        } else {
                            row.put("dwellMinutes", null);
                        }
                        row.put("vehiclesConfirmed", rs.getInt("vehicles_confirmed"));
                        return row;
                    },
                    operationPlanId);
        } catch (RuntimeException ex) {
            log.warn("loadCheckpointsForReport failed for {}: {}", operationPlanId, ex.getMessage());
            return List.of();
        }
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
            row.put("description", report.getDescription());
            rows.add(row);
        }
        return rows;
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

    private static Map<String, Object> devicesToMap(ClosingGates.DevicesGate g) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", g.isOk());
        m.put("expectedCodes", g.getExpectedCodes());
        m.put("returnedCodes", g.getReturnedCodes());
        long returnedCount = g.getByDevice().stream().filter(ClosingGates.DeviceReturnEntry::isReturned).count();
        m.put("returnedCount", returnedCount);
        m.put("deviceCount", g.getByDevice().size());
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
                    "Closing checklist is only available when plan is IN_PROGRESS or COMPLETED",
                    HttpStatus.CONFLICT);
        }

        return checklistRepository.findByOperationPlanId(operationPlanId)
                .orElseGet(() -> {
                    TourClosingChecklist created = new TourClosingChecklist();
                    created.setOperationPlanId(operationPlanId);
                    created.setStatus(TourClosingStatus.IN_PROGRESS);
                    ClosingGates gates = ClosingGates.template();
                    ensureHandoverVehiclesSeeded(operationPlanId, gates.getHandover());
                    ensureDevicesSeeded(operationPlanId, gates.getDevices());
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

    private void ensureDevicesSeeded(UUID operationPlanId, ClosingGates.DevicesGate devices) {
        ensureDevicesSeeded(
                operationPlanId,
                devices,
                trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId));
    }

    private void ensureDevicesSeeded(
            UUID operationPlanId,
            ClosingGates.DevicesGate devices,
            List<TrackerAssignment> activeHint) {
        List<TrackerAssignment> active = activeHint != null
                ? activeHint
                : trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId);
        List<OperationVehicle> vehicles = operationVehicleRepository
                .findByOperationPlanIdOrderByCreatedAtAsc(operationPlanId);
        Map<UUID, OperationVehicle> vehicleById = vehicles.stream()
                .collect(Collectors.toMap(OperationVehicle::getId, v -> v, (a, b) -> a, LinkedHashMap::new));

        Map<String, ClosingGates.DeviceReturnEntry> byCode = new LinkedHashMap<>();
        for (ClosingGates.DeviceReturnEntry existing : devices.getByDevice()) {
            if (StringUtils.hasText(existing.getDeviceCode())) {
                byCode.put(existing.getDeviceCode().trim().toUpperCase(Locale.ROOT), existing);
            }
        }

        for (TrackerAssignment assignment : active) {
            GpsDevice device = gpsDeviceRepository.findById(assignment.getDeviceId()).orElse(null);
            String code = device != null && StringUtils.hasText(device.getDeviceCode())
                    ? device.getDeviceCode().trim().toUpperCase(Locale.ROOT)
                    : null;
            if (!StringUtils.hasText(code)) {
                continue;
            }
            ClosingGates.DeviceReturnEntry entry = byCode.get(code);
            if (entry == null) {
                entry = new ClosingGates.DeviceReturnEntry();
                entry.setDeviceCode(code);
                entry.setReturned(false);
                byCode.put(code, entry);
                devices.getByDevice().add(entry);
            }
            entry.setAssignmentId(assignment.getId());
            entry.setDeviceId(assignment.getDeviceId());
            UUID responsibleVehicleId = resolveAssignmentVehicleId(operationPlanId, assignment);
            entry.setOperationVehicleId(responsibleVehicleId);
            entry.setLabel(resolveDeviceLabel(code, responsibleVehicleId, vehicleById));
        }

        for (OperationVehicle vehicle : vehicles) {
            if (!StringUtils.hasText(vehicle.getTrackerDeviceCode())) {
                continue;
            }
            String code = vehicle.getTrackerDeviceCode().trim().toUpperCase(Locale.ROOT);
            ClosingGates.DeviceReturnEntry entry = byCode.get(code);
            if (entry == null) {
                entry = new ClosingGates.DeviceReturnEntry();
                entry.setDeviceCode(code);
                entry.setReturned(false);
                byCode.put(code, entry);
                devices.getByDevice().add(entry);
            }
            if (entry.getOperationVehicleId() == null) {
                entry.setOperationVehicleId(vehicle.getId());
            }
            entry.setLabel(resolveDeviceLabel(code, vehicle.getId(), vehicleById));
        }

        // Preserve returned state from returnedCodes for legacy checklists without byDevice flags.
        syncReturnedFlagsFromCodes(devices);
        devices.setExpectedCodes(new ArrayList<>(byCode.keySet()));
        devices.recomputeOk();
    }

    private static String resolveDeviceLabel(
            String code, UUID operationVehicleId, Map<UUID, OperationVehicle> vehicleById) {
        OperationVehicle vehicle = operationVehicleId != null ? vehicleById.get(operationVehicleId) : null;
        if (vehicle != null) {
            String vehicleLabel = resolveVehicleLabel(vehicle);
            return vehicleLabel + " · " + code;
        }
        return code;
    }

    private UUID resolveAssignmentVehicleId(UUID operationPlanId, TrackerAssignment assignment) {
        if (assignment.getOperationVehicleId() != null) {
            return assignment.getOperationVehicleId();
        }
        if (!"SELECTED_STUDENT".equalsIgnoreCase(assignment.getTargetType())
                || assignment.getRosterStudentId() == null) {
            return null;
        }
        return operationVehicleRosters
                .findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(
                        operationPlanId, assignment.getRosterStudentId())
                .map(roster -> roster.getOperationVehicleId())
                .orElse(null);
    }

    private static boolean isExpectedDeviceCode(ClosingGates.DevicesGate devices, String code) {
        if (!StringUtils.hasText(code)) {
            return false;
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        if (devices.getExpectedCodes().stream().anyMatch(c -> normalized.equalsIgnoreCase(c))) {
            return true;
        }
        return findDeviceEntryByCode(devices, normalized) != null;
    }

    private static ClosingGates.DeviceReturnEntry findDeviceEntryByCode(
            ClosingGates.DevicesGate devices, String code) {
        if (!StringUtils.hasText(code)) {
            return null;
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        return devices.getByDevice().stream()
                .filter(e -> e.getDeviceCode() != null
                        && normalized.equals(e.getDeviceCode().trim().toUpperCase(Locale.ROOT)))
                .findFirst()
                .orElse(null);
    }

    private static void markDeviceEntryReturned(
            ClosingGates.DevicesGate devices,
            UUID assignmentId,
            String code,
            String source,
            Instant at,
            UUID actorId) {
        ClosingGates.DeviceReturnEntry entry = null;
        if (assignmentId != null) {
            entry = devices.getByDevice().stream()
                    .filter(e -> assignmentId.equals(e.getAssignmentId()))
                    .findFirst()
                    .orElse(null);
        }
        if (entry == null) {
            entry = findDeviceEntryByCode(devices, code);
        }
        if (entry == null) {
            return;
        }
        entry.setReturned(true);
        entry.setReturnedAt(at);
        entry.setReturnedBy(actorId);
        entry.setReturnedSource(source);
        if (StringUtils.hasText(code)) {
            entry.setDeviceCode(code.trim().toUpperCase(Locale.ROOT));
        }
    }

    private static void syncReturnedFlagsFromCodes(ClosingGates.DevicesGate devices) {
        Set<String> returned = normalizeCodes(devices.getReturnedCodes());
        Set<UUID> returnedIds = devices.getReturnedAssignmentIds() == null
                ? Set.of()
                : new LinkedHashSet<>(devices.getReturnedAssignmentIds());
        for (ClosingGates.DeviceReturnEntry entry : devices.getByDevice()) {
            boolean byCode = StringUtils.hasText(entry.getDeviceCode())
                    && returned.contains(entry.getDeviceCode().trim().toUpperCase(Locale.ROOT));
            boolean byAssignment = entry.getAssignmentId() != null
                    && returnedIds.contains(entry.getAssignmentId());
            if ((byCode || byAssignment) && !entry.isReturned()) {
                entry.setReturned(true);
                if (!StringUtils.hasText(entry.getReturnedSource())) {
                    entry.setReturnedSource("MANUAL");
                }
            }
        }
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
