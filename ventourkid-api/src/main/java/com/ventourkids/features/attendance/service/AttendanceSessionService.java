package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.event.AttendanceSessionClosedEvent;
import com.ventourkids.features.attendance.dto.ActiveAttendanceCheckpointResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceItineraryCheckpointResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceItineraryItemResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceItineraryResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceItineraryVehicleResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceStudentResponse;
import com.ventourkids.features.attendance.dto.AttendanceRecordResponse;
import com.ventourkids.features.attendance.dto.AttendanceSessionResultsResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceTourResponse;
import com.ventourkids.features.attendance.dto.CloseAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.OfflineSyncRequest;
import com.ventourkids.features.attendance.dto.OfflineSyncResponse;
import com.ventourkids.features.attendance.dto.OverrideAttendanceRecordRequest;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionRequest;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.TourAttendanceHistoryResponse;
import com.ventourkids.features.attendance.repository.AttendanceSessionJdbcRepository;
import com.ventourkids.features.attendance.repository.AttendanceSessionJdbcRepository.AttendanceRecordSnapshot;
import com.ventourkids.features.attendance.repository.AttendanceSessionJdbcRepository.HistoryActivityRow;
import com.ventourkids.features.attendance.repository.AttendanceSessionJdbcRepository.HistoryRecordRow;
import com.ventourkids.features.attendance.repository.AttendanceSessionJdbcRepository.HistorySessionRow;
import com.ventourkids.features.attendance.repository.AttendanceSessionJdbcRepository.HistoryStudentRow;
import com.ventourkids.features.attendance.repository.AttendanceSessionJdbcRepository.PlannedAttendanceItem;
import com.ventourkids.features.attendance.repository.AttendanceSessionJdbcRepository.StudentRosterItem;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.parent.service.TripFieldGrantService;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
import com.ventourkids.features.tracking.dto.CompleteCheckpointResponse;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse;
import com.ventourkids.features.tracking.dto.ManualCheckpointArrivalRequest;
import com.ventourkids.features.tracking.dto.OpsDto.CreateIncidentRequest;
import com.ventourkids.features.tracking.entity.IncidentReport;
import com.ventourkids.features.tracking.service.CheckpointProgressService;
import com.ventourkids.features.tracking.service.TrackingIncidentService;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.service.OperationPlanStateMachine;
import com.ventourkids.management.operationplan.service.OperationPlanTransitionEvent;
import com.ventourkids.management.operationplan.service.OperationPlanExecutionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
public class AttendanceSessionService {
    private static final List<String> VALID_FINAL_STATUSES = List.of("PENDING", "PRESENT", "ABSENT");

    private final AttendanceSessionJdbcRepository sessionRepository;
    private final ObjectMapper objectMapper;
    private final KafkaEventPublisher kafkaEventPublisher;
    private final OperationPlanRepository operationPlanRepository;
    private final OperationPlanStateMachine operationPlanStateMachine;
    private final TripFieldGrantService tripFieldGrantService;
    private final OperationPlanExecutionService operationPlanExecutionService;
    private final ApplicationEventPublisher eventPublisher;
    private final CheckpointProgressService checkpointProgressService;
    private final TrackingIncidentService trackingIncidentService;
    private final SchoolTourAccessService schoolTourAccessService;
    private final com.ventourkids.features.roster.service.RosterStudentNameResolver rosterStudentNameResolver;
    private final AuditLogRepository auditLogRepository;
    /**
     * Face-enrollment prep window (legacy). Kept for config compatibility; itinerary/prep access
     * uses {@link #upcomingAccessDays} so it matches the mobile "Sắp tới" list.
     */
    private final int prepLeadDays;
    /** Same window as {@link #listUpcomingTours(UUID, int)} default — dashboard must open what it lists. */
    private final int upcomingAccessDays;

    public AttendanceSessionService(
            AttendanceSessionJdbcRepository sessionRepository,
            ObjectMapper objectMapper,
            KafkaEventPublisher kafkaEventPublisher,
            OperationPlanRepository operationPlanRepository,
            OperationPlanStateMachine operationPlanStateMachine,
            TripFieldGrantService tripFieldGrantService,
            OperationPlanExecutionService operationPlanExecutionService,
            ApplicationEventPublisher eventPublisher,
            CheckpointProgressService checkpointProgressService,
            TrackingIncidentService trackingIncidentService,
            SchoolTourAccessService schoolTourAccessService,
            com.ventourkids.features.roster.service.RosterStudentNameResolver rosterStudentNameResolver,
            AuditLogRepository auditLogRepository,
            @Value("${app.face-enrollment.prep-lead-days:7}") int prepLeadDays,
            @Value("${app.attendance.upcoming-window-days:30}") int upcomingWindowDays) {
        this.rosterStudentNameResolver = rosterStudentNameResolver;
        this.sessionRepository = sessionRepository;
        this.objectMapper = objectMapper;
        this.kafkaEventPublisher = kafkaEventPublisher;
        this.operationPlanRepository = operationPlanRepository;
        this.operationPlanStateMachine = operationPlanStateMachine;
        this.tripFieldGrantService = tripFieldGrantService;
        this.operationPlanExecutionService = operationPlanExecutionService;
        this.eventPublisher = eventPublisher;
        this.checkpointProgressService = checkpointProgressService;
        this.trackingIncidentService = trackingIncidentService;
        this.schoolTourAccessService = schoolTourAccessService;
        this.auditLogRepository = auditLogRepository;
        this.prepLeadDays = Math.max(0, prepLeadDays);
        this.upcomingAccessDays = Math.max(this.prepLeadDays, Math.max(1, Math.min(upcomingWindowDays, 90)));
    }

    @Transactional(readOnly = true)
    public List<ActiveAttendanceTourResponse> listActiveTours(UUID actorId) {
        // Operational window: running today / in progress. Completed tours go to listTourHistory.
        // Prep beyond today lives in listUpcomingTours.
        // Staff (manager/ops with approve/manage) see all matching tours, not only assigned ones.
        return sessionRepository.findActiveGuideTours(
                actorId, isSchoolRep(actorId), hasStaffAttendanceOverride());
    }

    /**
     * Tours assigned to the actor with desired date in (today, today + days] that Ops đã READY.
     * Chỉ READY mới hiện ở "Sắp tới" — PLANNING/APPROVED/... chưa sẵn sàng vận hành thì ẩn.
     * Tour chạy hôm nay (hoặc booking đã ONGOING) thuộc listActiveTours — loại khỏi đây để một tour
     * không xuất hiện đồng thời ở cả hai tab "Đang chạy" và "Sắp tới".
     */
    @Transactional(readOnly = true)
    public List<ActiveAttendanceTourResponse> listUpcomingTours(UUID actorId, int days) {
        int window = Math.max(1, Math.min(days, 90));
        return sessionRepository.findUpcomingGuideTours(
                actorId, window, isSchoolRep(actorId), hasStaffAttendanceOverride());
    }

    /**
     * Completed tours assigned to the actor within the last {@code days} days.
     * Staff override lists all completed tours in the window (same scope as history detail).
     */
    @Transactional(readOnly = true)
    public List<ActiveAttendanceTourResponse> listTourHistory(UUID actorId, int days) {
        int window = Math.max(1, Math.min(days, 365));
        return sessionRepository.findHistoricalGuideTours(
                actorId, window, isSchoolRep(actorId), hasStaffAttendanceOverride());
    }

    private boolean isSchoolRep(UUID actorId) {
        return schoolTourAccessService.isSchoolRepresentative(actorId);
    }

    /**
     * Package-private delegate kept for tests — the actual logic now lives on the repository so
     * both the JDBC row mapper and the service map fields consistently.
     */
    static String resolveDisplayTourStatus(String bookingStatus, String planStatus, String closingStatus) {
        return AttendanceSessionJdbcRepository.resolveDisplayTourStatus(bookingStatus, planStatus, closingStatus);
    }

    @Transactional(readOnly = true)
    public List<ActiveAttendanceStudentResponse> listActiveTourStudents(
            UUID actorId,
            UUID tourId,
            UUID operationVehicleId) {
        ensureManagedTourInPrepWindow(actorId, tourId);
        List<UUID> actorVehicleIds = sessionRepository.findActorVehicleIds(actorId, tourId);
        List<UUID> vehicleFilters = resolveStudentVehicleFilters(
                actorVehicleIds, operationVehicleId);
        // Giáo viên đi cùng đoàn phụ trách cả chuyến đi, không riêng xe mình: khi client
        // không chỉ định xe (màn đăng ký khuôn mặt) thì trả toàn bộ học sinh của tour.
        // Có chỉ định xe (màn điểm danh) thì vẫn lọc theo xe đó như cũ.
        if (operationVehicleId == null && sessionRepository.isAccompanyingTeacher(actorId, tourId)) {
            vehicleFilters = List.of();
        }

        return sessionRepository.findActiveTourStudents(tourId, vehicleFilters).stream()
                .map(row -> new ActiveAttendanceStudentResponse(
                        row.rosterStudentId(),
                        row.studentCode(),
                        // Giải mã trong Java: raw rows từ repository không chạy @Convert của entity.
                        rosterStudentNameResolver.resolve(
                                row.fullNameEncrypted(),
                                row.fullNameMasked(),
                                row.rowNumber()),
                        row.dateOfBirth(),
                        row.gender(),
                        row.classId(),
                        row.className(),
                        row.operationVehicleId(),
                        row.vehicleLabel()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ActiveAttendanceCheckpointResponse> listActiveTourCheckpoints(UUID actorId, UUID tourId) {
        ensureManagedTourInPrepWindow(actorId, tourId);
        return sessionRepository.findActiveTourCheckpoints(tourId);
    }

    @Transactional(readOnly = true)
    public ActiveAttendanceItineraryResponse getActiveTourItinerary(UUID actorId, UUID tourId) {
        return getActiveTourItinerary(actorId, tourId, null);
    }

    @Transactional(readOnly = true)
    public ActiveAttendanceItineraryResponse getActiveTourItinerary(
            UUID actorId, UUID tourId, UUID requestedVehicleId) {
        ensureManagedTourInPrepWindow(actorId, tourId);
        List<ActiveAttendanceItineraryVehicleResponse> myVehicles =
                sessionRepository.findItineraryVehicles(actorId, tourId);
        List<UUID> myVehicleIds = myVehicles.stream().map(ActiveAttendanceItineraryVehicleResponse::id).toList();

        UUID primaryVehicleId = requestedVehicleId != null && myVehicleIds.contains(requestedVehicleId)
                ? requestedVehicleId
                : (myVehicleIds.isEmpty() ? null : myVehicleIds.get(0));
        CheckpointProgressResponse progress = primaryVehicleId == null
                ? null
                : checkpointProgressService.getProgress(tourId, primaryVehicleId);
        Map<UUID, CheckpointProgressResponse.CheckpointStopStatus> progressById = new LinkedHashMap<>();
        if (progress != null) {
            for (CheckpointProgressResponse.CheckpointStopStatus stop : progress.checkpoints()) {
                progressById.put(stop.id(), stop);
            }
        }

        List<ActiveAttendanceItineraryCheckpointResponse> checkpoints =
                sessionRepository.findItineraryCheckpoints(tourId).stream()
                        .map(row -> {
                            CheckpointProgressResponse.CheckpointStopStatus stop = progressById.get(row.id());
                            return new ActiveAttendanceItineraryCheckpointResponse(
                                    row.id(),
                                    row.sortOrder(),
                                    row.kind(),
                                    row.activityId(),
                                    row.name(),
                                    row.plannedStart(),
                                    row.activityName(),
                                    row.destinationName(),
                                    row.destinationId(),
                                    stop == null ? "PENDING" : stop.status(),
                                    stop == null ? null : stop.arrivedAt(),
                                    stop == null ? null : stop.completedAt(),
                                    stop != null && stop.activityDone());
                        })
                        .toList();

        List<ActiveAttendanceItineraryItemResponse> rawItems =
                sessionRepository.findItineraryItems(
                                tourId,
                                primaryVehicleId == null ? List.of() : List.of(primaryVehicleId))
                        .stream()
                        .map(row -> {
                            String executionStatus = operationPlanExecutionService.guideExecutionStatus(
                                    row.itemKind(),
                                    row.planItemId(),
                                    row.operationVehicleId(),
                                    primaryVehicleId == null ? List.of() : List.of(primaryVehicleId));
                            boolean completed = "COMPLETED".equals(executionStatus);
                            return new ActiveAttendanceItineraryItemResponse(
                                    row.planItemId(),
                                    row.itemKind(),
                                    row.checkpointId(),
                                    row.checkpointName(),
                                    row.checkpointKind(),
                                    row.operationVehicleId(),
                                    row.vehicleLabel(),
                                    row.title(),
                                    row.required(),
                                    row.plannedStart(),
                                    row.plannedEnd(),
                                    row.sortOrder(),
                                    row.activityId(),
                                    row.activityName(),
                                    row.destinationName(),
                                    executionStatus,
                                    completed,
                                    row.legType());
                        })
                        .toList();

        return new ActiveAttendanceItineraryResponse(
                tourId,
                myVehicleIds,
                myVehicles,
                checkpoints,
                rawItems,
                primaryVehicleId,
                progress == null ? null : progress.currentCheckpointId(),
                progress == null ? null : progress.currentCheckpointName(),
                progress == null ? null : progress.nextCheckpointId(),
                progress == null ? null : progress.nextCheckpointName());
    }

    @Transactional
    public CompleteCheckpointResponse completeActiveTourCheckpoint(
            UUID actorId,
            UUID tourId,
            UUID operationVehicleId,
            UUID checkpointId) {
        ensureManagedActiveTour(actorId, tourId);
        List<UUID> actorVehicleIds = sessionRepository.findActorVehicleIds(actorId, tourId);
        if (!actorVehicleIds.isEmpty() && !actorVehicleIds.contains(operationVehicleId)) {
            throw new AppException(
                    "ATT_VEHICLE_FORBIDDEN",
                    "Bạn không được phân công cho xe này",
                    HttpStatus.FORBIDDEN);
        }
        return checkpointProgressService.completeCheckpoint(
                actorId, tourId, operationVehicleId, checkpointId);
    }

    @Transactional
    public CheckpointProgressResponse recordManualCheckpointArrival(
            UUID actorId,
            UUID tourId,
            UUID operationVehicleId,
            UUID checkpointId,
            ManualCheckpointArrivalRequest request) {
        ensureManagedActiveTour(actorId, tourId);
        List<UUID> actorVehicleIds = sessionRepository.findActorVehicleIds(actorId, tourId);
        if (!actorVehicleIds.isEmpty() && !actorVehicleIds.contains(operationVehicleId)) {
            throw new AppException("ATT_VEHICLE_FORBIDDEN", "Bạn không được phân công cho xe này", HttpStatus.FORBIDDEN);
        }
        return checkpointProgressService.recordManualArrival(
                actorId, tourId, operationVehicleId, checkpointId, request);
    }

    @Transactional
    public CheckpointProgressResponse markCheckpointActivityDone(
            UUID actorId,
            UUID tourId,
            UUID operationVehicleId,
            UUID checkpointId) {
        ensureManagedActiveTour(actorId, tourId);
        List<UUID> actorVehicleIds = sessionRepository.findActorVehicleIds(actorId, tourId);
        if (!actorVehicleIds.isEmpty() && !actorVehicleIds.contains(operationVehicleId)) {
            throw new AppException(
                    "ATT_VEHICLE_FORBIDDEN",
                    "Bạn không được phân công cho xe này",
                    HttpStatus.FORBIDDEN);
        }
        return checkpointProgressService.markActivityDone(
                actorId, tourId, operationVehicleId, checkpointId);
    }

    @Transactional(readOnly = true)
    public List<ActiveAttendanceSessionResponse> listActiveTourSessions(UUID actorId, UUID tourId) {
        ensureManagedTourInPrepWindow(actorId, tourId);
        // operationVehicleId lets the mobile client tell whether an OPEN session it finds for this
        // checkpoint actually belongs to the vehicle it currently has selected before silently
        // reusing it as "the" active session — see FaceVectorService.resolveOperationVehicleIdForSession
        // for the same source column used server-side during face-attendance capture.
        return sessionRepository.findActiveTourSessions(tourId).stream()
                .map(row -> new ActiveAttendanceSessionResponse(
                        row.sessionId(),
                        row.checkpointId(),
                        row.planItemId(),
                        row.operationVehicleId(),
                        row.sessionName(),
                        row.sessionType(),
                        row.status(),
                        row.startedAt(),
                        row.closedAt(),
                        summarize(row.sessionId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public TourAttendanceHistoryResponse getTourAttendanceHistory(
            UUID actorId, UUID tourId, UUID planItemId, UUID checkpointId) {
        ensureCanViewAttendanceHistory(actorId, tourId);
        ActiveAttendanceTourResponse tour = loadTourMeta(actorId, tourId);
        List<HistoryActivityRow> allActivities = sessionRepository.loadHistoryActivities(tourId);
        List<HistorySessionRow> sessions = sessionRepository.loadHistorySessions(tourId);
        List<HistoryStudentRow> roster = sessionRepository.loadHistoryRoster(tourId);
        List<HistoryRecordRow> records = sessionRepository.loadHistoryRecords(tourId);

        List<AttendanceHistoryBinder.ActivityRef> activityRefs = allActivities.stream()
                .map(activity -> new AttendanceHistoryBinder.ActivityRef(
                        activity.planItemId(),
                        activity.checkpointId(),
                        activity.plannedStart(),
                        activity.operationVehicleId(),
                        activity.legType()))
                .toList();
        List<AttendanceHistoryBinder.SessionRef> sessionRefs = sessions.stream()
                .map(session -> new AttendanceHistoryBinder.SessionRef(
                        session.sessionId(),
                        session.checkpointId(),
                        session.planItemId(),
                        session.operationVehicleId(),
                        session.status(),
                        session.startedAt()))
                .toList();
        Map<UUID, HistorySessionRow> sessionsById = new LinkedHashMap<>();
        for (HistorySessionRow session : sessions) {
            sessionsById.put(session.sessionId(), session);
        }
        // A session doesn't carry its own vehicle label (only the roster rows do) — build the
        // lookup once from whichever roster row happens to be on that vehicle.
        Map<UUID, String> vehicleLabelByVehicleId = new LinkedHashMap<>();
        for (HistoryStudentRow student : roster) {
            if (student.operationVehicleId() != null && student.vehicleLabel() != null) {
                vehicleLabelByVehicleId.putIfAbsent(student.operationVehicleId(), student.vehicleLabel());
            }
        }

        List<HistoryActivityRow> activities = allActivities;
        if (planItemId != null) {
            activities = allActivities.stream()
                    .filter(activity -> planItemId.equals(activity.planItemId()))
                    .toList();
        } else if (checkpointId != null) {
            activities = allActivities.stream()
                    .filter(activity -> checkpointId.equals(activity.checkpointId()))
                    .toList();
        }

        boolean includeSameLegSiblings = planItemId != null;
        List<TourAttendanceHistoryResponse.ActivityHistory> activityHistories = new ArrayList<>();
        for (HistoryActivityRow activity : activities) {
            AttendanceHistoryBinder.ActivityRef activityRef = new AttendanceHistoryBinder.ActivityRef(
                    activity.planItemId(),
                    activity.checkpointId(),
                    activity.plannedStart(),
                    activity.operationVehicleId(),
                    activity.legType());
            List<AttendanceHistoryBinder.SessionRef> picked = AttendanceHistoryBinder.matchingSessions(
                    activityRef, activityRefs, sessionRefs, includeSameLegSiblings);
            List<HistorySessionRow> activitySessions = picked.stream()
                    .map(session -> sessionsById.get(session.sessionId()))
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(
                            HistorySessionRow::startedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();

            Set<UUID> sessionVehicleIds = activitySessions.stream()
                    .map(HistorySessionRow::operationVehicleId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            List<HistoryStudentRow> activityRoster = roster.stream()
                    .filter(student -> belongsToHistoryRoster(
                            student, activity.operationVehicleId(), sessionVehicleIds))
                    .toList();

            Map<UUID, HistoryRecordRow> latestByStudent = new LinkedHashMap<>();
            for (HistorySessionRow session : activitySessions) {
                for (HistoryRecordRow record : records) {
                    if (!session.sessionId().equals(record.sessionId())) {
                        continue;
                    }
                    HistoryRecordRow existing = latestByStudent.get(record.rosterStudentId());
                    if (existing == null || AttendanceHistoryBinder.preferRecord(
                            record.status(),
                            record.recordedAt(),
                            existing.status(),
                            existing.recordedAt())) {
                        latestByStudent.put(record.rosterStudentId(), record);
                    }
                }
            }

            List<TourAttendanceHistoryResponse.StudentHistory> students = new ArrayList<>();
            for (HistoryStudentRow student : activityRoster) {
                HistoryRecordRow record = latestByStudent.get(student.rosterStudentId());
                students.add(toStudentHistory(student, record));
            }
            students.sort(Comparator
                    .comparing(TourAttendanceHistoryResponse.StudentHistory::className,
                            Comparator.nullsLast(String::compareToIgnoreCase))
                    .thenComparing(TourAttendanceHistoryResponse.StudentHistory::fullName,
                            Comparator.nullsLast(String::compareToIgnoreCase)));

            Map<String, Integer> summary = summarizeStudents(students);
            List<TourAttendanceHistoryResponse.SessionHistory> sessionHistories = activitySessions.stream()
                    .map(session -> {
                        // Each session is opened for exactly one vehicle (_startSession requires a
                        // vehicleId) — scope its snapshot to that vehicle's own roster instead of
                        // activityRoster, which is the union across every vehicle that ever ran a
                        // session at this checkpoint. Falls back to the unscoped roster only for
                        // legacy sessions recorded without a vehicle at all.
                        List<HistoryStudentRow> sessionRoster = session.operationVehicleId() != null
                                ? activityRoster.stream()
                                        .filter(student -> session.operationVehicleId()
                                                .equals(student.operationVehicleId()))
                                        .toList()
                                : activityRoster;

                        Map<UUID, HistoryRecordRow> recordsForSession = new LinkedHashMap<>();
                        for (HistoryRecordRow record : records) {
                            if (!session.sessionId().equals(record.sessionId())) {
                                continue;
                            }
                            HistoryRecordRow existing = recordsForSession.get(record.rosterStudentId());
                            if (existing == null || AttendanceHistoryBinder.preferRecord(
                                    record.status(),
                                    record.recordedAt(),
                                    existing.status(),
                                    existing.recordedAt())) {
                                recordsForSession.put(record.rosterStudentId(), record);
                            }
                        }
                        List<TourAttendanceHistoryResponse.StudentHistory> sessionStudents = new ArrayList<>();
                        for (HistoryStudentRow student : sessionRoster) {
                            sessionStudents.add(toStudentHistory(
                                    student, recordsForSession.get(student.rosterStudentId())));
                        }
                        sessionStudents.sort(Comparator
                                .comparing(TourAttendanceHistoryResponse.StudentHistory::className,
                                        Comparator.nullsLast(String::compareToIgnoreCase))
                                .thenComparing(TourAttendanceHistoryResponse.StudentHistory::fullName,
                                        Comparator.nullsLast(String::compareToIgnoreCase)));
                        return new TourAttendanceHistoryResponse.SessionHistory(
                                session.sessionId(),
                                session.sessionName(),
                                session.sessionType(),
                                session.status(),
                                session.startedAt(),
                                session.closedAt(),
                                session.startedByName(),
                                session.operationVehicleId(),
                                session.operationVehicleId() == null
                                        ? null
                                        : vehicleLabelByVehicleId.get(session.operationVehicleId()),
                                sessionStudents);
                    })
                    .toList();

            activityHistories.add(new TourAttendanceHistoryResponse.ActivityHistory(
                    activity.planItemId(),
                    activity.checkpointId(),
                    activity.title(),
                    activity.activityName(),
                    activity.destinationName(),
                    activity.checkpointName(),
                    activity.checkpointKind(),
                    activity.itemKind(),
                    activity.legType(),
                    activity.plannedStart(),
                    activity.plannedEnd(),
                    activity.operationVehicleId(),
                    activity.vehicleLabel(),
                    summary,
                    sessionHistories,
                    students));
        }

        return new TourAttendanceHistoryResponse(
                tour.tourId(),
                tour.tourName(),
                tour.status(),
                tour.tourDate(),
                tour.schoolId(),
                tour.schoolName(),
                tour.rosterCount(),
                activityHistories);
    }

    @Transactional
    public StartAttendanceSessionResponse startSession(UUID actorId, StartAttendanceSessionRequest request) {
        rejectSchoolRepOperate(actorId);
        PlannedAttendanceItem item = loadPlannedAttendanceItem(
                request.planItemId(), request.tourId(), request.checkpointId(), request.operationVehicleId());
        UUID operationPlanId = item.operationPlanId();
        UUID checkpointId = item.checkpointId();
        UUID planItemId = item.planItemId();
        if (request.tourId() != null && !operationPlanId.equals(request.tourId())) {
            throw new AppException("ATT_PLAN_ITEM_MISMATCH",
                    "tourId không khớp với planItemId", HttpStatus.BAD_REQUEST);
        }
        if (request.checkpointId() != null && !checkpointId.equals(request.checkpointId())) {
            throw new AppException("ATT_PLAN_ITEM_MISMATCH",
                    "checkpointId không khớp với planItemId", HttpStatus.BAD_REQUEST);
        }
        ensureManagedActiveTour(actorId, operationPlanId);
        ensurePlanExecutable(operationPlanId);

        UUID operationVehicleId = request.operationVehicleId();
        ensureVehicleOnPlan(operationPlanId, operationVehicleId);
        checkpointProgressService.assertCheckpointActionsOpen(
                operationPlanId, operationVehicleId, checkpointId);
        if (operationVehicleId != null
                && !tripFieldGrantService.hasActive(
                        actorId, operationPlanId, TripFieldGrantService.CAP_ATTENDANCE_OPERATE, operationVehicleId)
                && !hasStaffAttendanceOverride()) {
            // Field adults must have an active grant; staff/guide paths keep working without grants.
            // If actor has neither grant nor staff override, still allow authenticated users for MVP
            // when they are guides — grant check only blocks when grant table says they are field adults.
            if (sessionRepository.hasActiveFieldGrant(actorId, operationPlanId)) {
                throw new AppException(
                        "ATT_GRANT_REQUIRED",
                        "Không có quyền điểm danh đang hiệu lực cho xe này",
                        HttpStatus.FORBIDDEN);
            }
        }

        if (operationVehicleId != null && sessionRepository.hasAttendanceSessionVehicleColumn()) {
            UUID existingOpen = sessionRepository.findOpenSession(
                    operationPlanId, checkpointId, operationVehicleId, planItemId);
            if (existingOpen != null) {
                int studentCount = sessionRepository.countSessionRecords(existingOpen);
                return new StartAttendanceSessionResponse(
                        existingOpen,
                        checkpointId,
                        "OPEN",
                        studentCount,
                        OperationPlanExecutionService.scheduleWarning(
                                item.plannedStart(), item.plannedEnd(), Instant.now()));
            }

            // Same attendance stop: reopen the latest CLOSED session so the guide continues
            // editing prior PRESENT/ABSENT marks instead of starting a blank PENDING roster.
            UUID latestClosed = sessionRepository.findLatestClosedSession(
                    operationPlanId, checkpointId, operationVehicleId, planItemId);
            if (latestClosed != null) {
                ensureRequiredVehicleInspectionConfirmed(operationPlanId, checkpointId, operationVehicleId);
                sessionRepository.reopenSessionRow(latestClosed);
                int studentCount = sessionRepository.countSessionRecords(latestClosed);
                Map<String, Object> reopenPayload = new LinkedHashMap<>();
                reopenPayload.put("sessionId", latestClosed);
                reopenPayload.put("tourId", operationPlanId);
                reopenPayload.put("planItemId", planItemId);
                reopenPayload.put("checkpointId", checkpointId);
                reopenPayload.put("operationVehicleId", operationVehicleId);
                reopenPayload.put("studentCount", studentCount);
                reopenPayload.put("reopened", true);
                kafkaEventPublisher.publishAttendanceEvent("ATTENDANCE_SESSION_REOPENED", reopenPayload);
                writeAudit(latestClosed, checkpointId, null, actorId, "SESSION_REOPENED", null, reopenPayload);
                return new StartAttendanceSessionResponse(
                        latestClosed,
                        checkpointId,
                        "OPEN",
                        studentCount,
                        OperationPlanExecutionService.scheduleWarning(
                                item.plannedStart(), item.plannedEnd(), Instant.now()));
            }
        }

        ensureRequiredVehicleInspectionConfirmed(operationPlanId, checkpointId, operationVehicleId);

        UUID sessionId = UUID.randomUUID();
        List<StudentRosterItem> students = operationVehicleId != null
                ? sessionRepository.loadRosterByVehicle(operationPlanId, operationVehicleId)
                : sessionRepository.loadRoster(operationPlanId, request.groupIds());
        UUID schoolId = students.isEmpty() ? null : students.get(0).schoolId();
        String sessionType = normalizeSessionType(request.sessionType());

        sessionRepository.insertAttendanceSession(
                sessionId,
                operationPlanId,
                schoolId,
                checkpointId,
                operationVehicleId,
                planItemId,
                sessionType,
                actorId);

        List<UUID> rosterStudentIds = students.stream().map(StudentRosterItem::rosterStudentId).toList();
        // Carry an ABSENT student's (and their reason's) most recent status forward into this new
        // session instead of leaving them PENDING again — a student absent at pickup stays absent
        // for the rest of the tour without the guide re-entering the same reason at every stop.
        // Computed here (same DB round trip as everything else in startSession) so the client's
        // normal roster load already reflects it — no extra request, no follow-up refresh to race.
        Map<UUID, String> carriedAbsentReasons =
                sessionRepository.findLatestAbsentReasons(operationPlanId, rosterStudentIds);
        sessionRepository.insertPendingAttendanceRecords(
                sessionId,
                checkpointId,
                rosterStudentIds,
                carriedAbsentReasons);

        if (sessionRepository.hasAttendanceSessionNameColumn() && StringUtils.hasText(request.sessionName())) {
            sessionRepository.updateSessionName(sessionId, request.sessionName().trim());
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sessionId", sessionId);
        payload.put("tourId", operationPlanId);
        payload.put("planItemId", planItemId);
        payload.put("checkpointId", checkpointId);
        payload.put("sessionName", request.sessionName());
        payload.put("operationVehicleId", operationVehicleId);
        payload.put("schoolId", schoolId);
        payload.put("studentCount", students.size());
        kafkaEventPublisher.publishAttendanceEvent("ATTENDANCE_SESSION_STARTED", payload);
        String scheduleWarning = OperationPlanExecutionService.scheduleWarning(
                item.plannedStart(), item.plannedEnd(), Instant.now());
        if (scheduleWarning != null) {
            payload.put("scheduleWarning", scheduleWarning);
        }
        writeAudit(sessionId, checkpointId, null, actorId, "SESSION_STARTED", null, payload);

        tryAutoStartPlan(operationPlanId, checkpointId, actorId);

        return new StartAttendanceSessionResponse(
                sessionId, checkpointId, "OPEN", students.size(), scheduleWarning);
    }

    /**
     * businessflow.md §8.2 (Q21): Guide đằng nào cũng phải mở điểm danh lúc đón — dùng chính hành
     * động đó làm trigger {@code READY→IN_PROGRESS} thay vì một nút "bắt đầu chuyến" riêng dễ quên
     * (đây chính là lý do event START chưa từng được gọi ở đâu trước khi có method này). Xe đầu
     * boarding là đủ cho cả plan — nhiều xe không cần chờ đủ N xe (khớp convoy doctrine, §8.2).
     * Guard: đúng planned_date theo current_date của DB (không dùng LocalDate.now() vì JVM có thể
     * chạy múi giờ khác Postgres — mọi query ngày khác của feature này đều so với current_date).
     * Không phải PICKUP, plan không còn READY, hoặc sai ngày → bỏ qua lặng lẽ; guard READY tự nó
     * đảm bảo idempotent nên mọi phiên PICKUP (kể cả mở phiên mới) đều có thể trigger.
     * Lỗi ở đây không được làm hỏng luồng mở điểm danh chính.
     */
    private void tryAutoStartPlan(UUID operationPlanId, UUID checkpointId, UUID actorId) {
        try {
            String kind = sessionRepository.findCheckpointKind(checkpointId);
            if (!"PICKUP".equals(kind)) {
                return;
            }
            OperationPlan plan = operationPlanRepository.findById(operationPlanId).orElse(null);
            if (plan == null || plan.getStatus() != OperationPlanStatus.READY) {
                return;
            }
            LocalDate today = sessionRepository.findDatabaseCurrentDate();
            if (plan.getPlannedDate() == null || !plan.getPlannedDate().equals(today)) {
                return;
            }
            operationPlanStateMachine.transition(plan, OperationPlanTransitionEvent.START, actorId,
                    "Auto-start: mo diem danh dau tien tai checkpoint PICKUP (businessflow.md §8.2)");
            operationPlanRepository.save(plan);
        } catch (Exception exception) {
            // plan.status có thể đã đổi trong bộ nhớ (dirty-checked bởi Hibernate ở cuối transaction)
            // dù nhánh này throw giữa chừng (vd đồng bộ booking lỗi) — không rollback cả transaction,
            // chỉ bỏ qua phần auto-start bị lỗi, không được làm hỏng luồng mở điểm danh chính.
            log.warn("Auto-start operation plan {} hit an error mid-transition (may be partially applied): {}",
                    operationPlanId, exception.getMessage());
        }
    }

    private PlannedAttendanceItem loadPlannedAttendanceItem(
            UUID planItemId,
            UUID tourId,
            UUID checkpointId,
            UUID operationVehicleId) {
        if (planItemId != null) {
            PlannedAttendanceItem item = sessionRepository.findPlannedAttendanceItemById(planItemId);
            if (item == null) {
                throw new AppException(
                        "ATT_PLAN_ITEM_INVALID",
                        "Không tìm thấy hoạt động điểm danh trong lịch trình",
                        HttpStatus.NOT_FOUND);
            }
            return item;
        }

        if (tourId != null && checkpointId != null) {
            PlannedAttendanceItem item = sessionRepository.findPlannedAttendanceItemByTourAndCheckpoint(
                    tourId, checkpointId, operationVehicleId);
            if (item != null) {
                return item;
            }
        }

        throw new AppException(
                "ATT_PLAN_ITEM_INVALID",
                "Không tìm thấy hoạt động điểm danh trong lịch trình",
                HttpStatus.NOT_FOUND);
    }

    private void ensurePlanExecutable(UUID operationPlanId) {
        String status = sessionRepository.findOperationPlanStatus(operationPlanId);
        if (!List.of("READY", "IN_PROGRESS").contains(status)) {
            throw new AppException("ATT_PLAN_NOT_EXECUTABLE",
                    "Kế hoạch vận hành phải ở trạng thái sẵn sàng hoặc đang thực hiện", HttpStatus.CONFLICT);
        }
    }

    /**
     * Chặn mở điểm danh tại checkpoint PICKUP khi item VEHICLE_INSPECTION required của xe đó
     * (anchor cùng checkpoint) chưa được giáo viên xác nhận. Xác nhận được ghi vào
     * {@code vehicle_inspection_config -> 'confirmations'} với key là operationVehicleId hoặc "ALL"
     * (xem VehicleInspectionService.resolveVehicleKey). Dùng jsonb_exists thay toán tử {@code ?}
     * để không xung đột với JDBC placeholder.
     */
    private void ensureRequiredVehicleInspectionConfirmed(
            UUID operationPlanId, UUID checkpointId, UUID operationVehicleId) {
        if (checkpointId == null || operationVehicleId == null) {
            return;
        }
        String kind = sessionRepository.findCheckpointKind(checkpointId);
        if (!"PICKUP".equals(kind)) {
            return;
        }
        int unconfirmed = sessionRepository.countUnconfirmedVehicleInspections(
                operationPlanId, checkpointId, operationVehicleId);
        if (unconfirmed > 0) {
            throw new AppException("ATT_VEHICLE_INSPECTION_REQUIRED",
                    "Giáo viên chưa xác nhận kiểm tra tình trạng xe cho xe này — hoàn thành kiểm tra xe trước khi mở điểm danh.",
                    HttpStatus.CONFLICT);
        }
    }

    private void ensureVehicleOnPlan(UUID operationPlanId, UUID operationVehicleId) {
        if (operationVehicleId == null) {
            throw new AppException("ATT_VEHICLE_REQUIRED",
                    "Cần chọn xe", HttpStatus.BAD_REQUEST);
        }
        if (sessionRepository.countVehicleOnPlan(operationVehicleId, operationPlanId) == 0) {
            throw new AppException("ATT_VEHICLE_INVALID",
                    "Xe không thuộc kế hoạch vận hành này", HttpStatus.BAD_REQUEST);
        }
    }

    private boolean hasStaffAttendanceOverride() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        return auth.getAuthorities().stream()
                .map(org.springframework.security.core.GrantedAuthority::getAuthority)
                .anyMatch(a -> a.equals("OPERATIONPLAN_MANAGE")
                        || a.equals("OPERATIONPLAN_APPROVE")
                        || a.equals("TRACKING_STAFF_MANAGE"));
    }

    @Transactional(readOnly = true)
    public AttendanceSessionResultsResponse getResults(UUID sessionId) {
        String status = sessionStatus(sessionId);
        List<AttendanceSessionResultsResponse.RecordItem> records =
                sessionRepository.findSessionResults(sessionId).stream()
                        .map(row -> new AttendanceSessionResultsResponse.RecordItem(
                                row.rosterStudentId(),
                                row.checkpointId(),
                                rosterStudentNameResolver.resolve(
                                        row.fullNameEncrypted(),
                                        row.fullNameMasked(),
                                        row.rowNumber()),
                                row.finalStatus(),
                                row.method(),
                                row.confidence(),
                                row.overrideReason()))
                        .toList();

        return new AttendanceSessionResultsResponse(sessionId, status, summarize(sessionId), records);
    }

    @Transactional
    public AttendanceRecordResponse overrideRecord(
            UUID actorId,
            UUID sessionId,
            UUID rosterStudentId,
            OverrideAttendanceRecordRequest request) {
        rejectSchoolRepOperate(actorId);
        assertSessionOpen(sessionId);
        String finalStatus = normalizeFinalStatus(request.finalStatus());
        if (!StringUtils.hasText(request.reason())) {
            throw new AppException("ATT-004", "Cần nhập lý do khi chỉnh sửa thủ công", HttpStatus.BAD_REQUEST);
        }
        ensureRosterStudentInSession(sessionId, rosterStudentId);
        UUID checkpointId = resolveRecordCheckpointId(sessionId, request.checkpointId());

        sessionRepository.upsertAttendanceRecordOverride(
                sessionId,
                checkpointId,
                rosterStudentId,
                finalStatus,
                request.reason().trim(),
                actorId);

        Map<String, Object> payload = Map.of(
                "sessionId", sessionId,
                "checkpointId", checkpointId,
                "rosterStudentId", rosterStudentId,
                "finalStatus", finalStatus,
                "reason", request.reason().trim(),
                "actorId", actorId);
        writeAudit(sessionId, checkpointId, rosterStudentId, actorId, "RECORD_OVERRIDDEN", request.reason().trim(), payload);
        kafkaEventPublisher.publishAttendanceEvent("RECORD_OVERRIDDEN", payload);

        return loadRecord(sessionId, checkpointId, rosterStudentId);
    }

    @Transactional
    public CloseAttendanceSessionResponse closeSession(UUID actorId, UUID sessionId) {
        rejectSchoolRepOperate(actorId);
        assertSessionOpen(sessionId);
        Map<String, Integer> summary = summarize(sessionId);
        // Used to auto-mark every PENDING student ABSENT here and close anyway — silently
        // deciding "no scan = absent" for the guide. Now the guide must explicitly account for
        // every student (mark them present or override them absent with a reason) before the
        // session can close at all; closing is refused instead of guessing on their behalf.
        int pendingCount = summary.getOrDefault("pending", 0);
        if (pendingCount > 0) {
            throw new AppException(
                    "ATT-010",
                    "Bạn cần điểm danh hết học sinh trước khi đóng phiên (còn "
                            + pendingCount + " em chưa điểm danh)",
                    HttpStatus.CONFLICT);
        }

        Instant closedAt = Instant.now();
        sessionRepository.closeSessionRow(sessionId, actorId, Timestamp.from(closedAt), toJson(summary));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventType", "ATTENDANCE_SESSION_CLOSED");
        payload.put("sessionId", sessionId);
        payload.put("closedAt", closedAt);
        payload.put("closedBy", actorId);
        payload.put("summary", summary);
        kafkaEventPublisher.publishAttendanceEvent("ATTENDANCE_SESSION_CLOSED", payload);
        eventPublisher.publishEvent(new AttendanceSessionClosedEvent(sessionId, actorId, summary, closedAt));
        writeAudit(sessionId, resolveRecordCheckpointId(sessionId, null), null, actorId, "SESSION_CLOSED", null, payload);

        return new CloseAttendanceSessionResponse(sessionId, "CLOSED", closedAt, summary);
    }

    @Transactional
    public OfflineSyncResponse syncOffline(UUID actorId, OfflineSyncRequest request) {
        int synced = 0;
        int conflicts = 0;
        List<OfflineSyncResponse.RecordResult> results = new ArrayList<>();
        List<OfflineSyncResponse.CommandResult> commandResults = new ArrayList<>();

        // Every ATTENDANCE_MARK — whether a plain queued record or a command — is collected up
        // front and processed together in ONE batched pass (syncOfflineAttendanceRecordsBatch)
        // instead of one full validate-then-write round trip per item. Order doesn't matter to the
        // mobile client: applySyncSummary() looks results up by syncKey/clientMutationId, not by
        // array position (offline_attendance_data_source.dart), so folding these out of the
        // records/commands interleaving here is safe.
        List<AttendanceMarkEntry> markEntries = new ArrayList<>();
        if (request.records() != null) {
            for (OfflineSyncRequest.RecordItem item : request.records()) {
                markEntries.add(new AttendanceMarkEntry(item, "ATTENDANCE_MARK", null));
            }
        }
        if (request.commands() != null) {
            for (OfflineSyncRequest.CommandItem command : request.commands()) {
                if ("ATTENDANCE_MARK".equals(normalizeCommandType(command.type()))) {
                    markEntries.add(new AttendanceMarkEntry(
                            attendanceRecordFromCommand(command), "ATTENDANCE_MARK", command));
                }
            }
        }
        List<OfflineSyncResponse.RecordResult> markResults =
                syncOfflineAttendanceRecordsBatch(actorId, markEntries);
        for (int i = 0; i < markEntries.size(); i++) {
            AttendanceMarkEntry entry = markEntries.get(i);
            OfflineSyncResponse.RecordResult result = markResults.get(i);
            results.add(result);
            boolean isSynced = "SYNCED".equals(result.result());
            if (isSynced) {
                synced++;
            } else {
                conflicts++;
            }
            if (entry.command() != null) {
                commandResults.add(isSynced
                        ? OfflineSyncResponse.CommandResult.synced(entry.command().clientMutationId(), entry.type())
                        : OfflineSyncResponse.CommandResult.conflict(
                                entry.command().clientMutationId(),
                                entry.type(),
                                result.conflictCode(),
                                result.serverVersion(),
                                result.serverUpdatedAt(),
                                result.serverValue()));
            }
        }

        if (request.commands() != null) {
            for (OfflineSyncRequest.CommandItem command : request.commands()) {
                String type = normalizeCommandType(command.type());
                if ("ATTENDANCE_MARK".equals(type)) {
                    continue; // already handled in the batched pass above
                }

                if ("INCIDENT_CREATE".equals(type)) {
                    CreateIncidentRequest incidentRequest = objectMapper.convertValue(
                            command.payload(),
                            CreateIncidentRequest.class);
                    if (!StringUtils.hasText(incidentRequest.getIdempotencyKey())) {
                        incidentRequest.setIdempotencyKey(command.clientMutationId().toString());
                    }
                    incidentRequest.setOfflineCreated(true);
                    IncidentReport incident = trackingIncidentService.createIncident(incidentRequest, actorId);
                    synced++;
                    commandResults.add(new OfflineSyncResponse.CommandResult(
                            command.clientMutationId(),
                            type,
                            "SYNCED",
                            null,
                            incident.getUpdatedAt() == null ? null : incident.getUpdatedAt().toEpochMilli(),
                            incident.getUpdatedAt(),
                            Map.of("incidentId", incident.getId(), "status", incident.getStatus())));
                    continue;
                }

                if ("CHECKPOINT_COMPLETE".equals(type)) {
                    OfflineCheckpointCompletePayload payload = objectMapper.convertValue(
                            command.payload(),
                            OfflineCheckpointCompletePayload.class);
                    CompleteCheckpointResponse checkpoint = completeActiveTourCheckpoint(
                            actorId,
                            payload.tourId(),
                            payload.operationVehicleId(),
                            payload.checkpointId());
                    Map<String, Object> checkpointValue = new LinkedHashMap<>();
                    checkpointValue.put("tourId", checkpoint.tourId());
                    checkpointValue.put("operationVehicleId", checkpoint.operationVehicleId());
                    checkpointValue.put("completedCheckpointId", checkpoint.completedCheckpointId());
                    checkpointValue.put("completedCheckpointName", checkpoint.completedCheckpointName());
                    checkpointValue.put("completedAt", checkpoint.completedAt());
                    checkpointValue.put("currentCheckpointId", checkpoint.currentCheckpointId());
                    checkpointValue.put("nextCheckpointId", checkpoint.nextCheckpointId());
                    checkpointValue.put("promptTourClosing", checkpoint.promptTourClosing());
                    synced++;
                    commandResults.add(new OfflineSyncResponse.CommandResult(
                            command.clientMutationId(),
                            type,
                            "SYNCED",
                            null,
                            null,
                            checkpoint.completedAt(),
                            checkpointValue));
                    continue;
                }

                if ("ATTENDANCE_SESSION_CLOSE".equals(type)) {
                    UUID sessionId = parsePayloadUuid(command.payload(), "attendanceSessionId");
                    try {
                        CloseAttendanceSessionResponse closed = closeSession(actorId, sessionId);
                        Map<String, Object> closeValue = new LinkedHashMap<>();
                        closeValue.put("attendanceSessionId", closed.sessionId());
                        closeValue.put("status", closed.status());
                        closeValue.put("closedAt", closed.closedAt());
                        closeValue.put("summary", closed.summary());
                        synced++;
                        commandResults.add(new OfflineSyncResponse.CommandResult(
                                command.clientMutationId(),
                                type,
                                "SYNCED",
                                null,
                                null,
                                closed.closedAt(),
                                closeValue));
                    } catch (AppException ex) {
                        if ("ATT-003".equals(ex.getCode())) {
                            synced++;
                            commandResults.add(OfflineSyncResponse.CommandResult.synced(command.clientMutationId(), type));
                        } else if ("ATT-010".equals(ex.getCode())) {
                            // Queued while offline before every student got marked — surface as a
                            // conflict on THIS command instead of aborting the whole sync batch
                            // (any other queued marks/commands in the same request must still go
                            // through). The guide sees it and marks the rest, then closes again.
                            conflicts++;
                            commandResults.add(OfflineSyncResponse.CommandResult.conflict(
                                    command.clientMutationId(),
                                    type,
                                    ex.getCode(),
                                    null,
                                    null,
                                    Map.of("message", ex.getMessage())));
                        } else {
                            throw ex;
                        }
                    }
                    continue;
                }



                conflicts++;
                commandResults.add(OfflineSyncResponse.CommandResult.conflict(
                        command.clientMutationId(),
                        type,
                        "UNSUPPORTED_COMMAND",
                        null,
                        null,
                        Map.of("supportedTypes", List.of(
                                "ATTENDANCE_MARK",
                                "ATTENDANCE_SESSION_CLOSE",
                                "INCIDENT_CREATE",
                                "CHECKPOINT_COMPLETE"))));
            }
        }

        return new OfflineSyncResponse(synced, conflicts, results, commandResults);
    }

    private UUID parsePayloadUuid(Map<String, Object> payload, String key) {
        Object raw = payload.get(key);
        if (raw == null || !StringUtils.hasText(raw.toString())) {
            throw new AppException("OFFLINE_COMMAND_INVALID",
                    "Lệnh offline thiếu trường bắt buộc: " + key,
                    HttpStatus.BAD_REQUEST);
        }
        try {
            return UUID.fromString(raw.toString());
        } catch (IllegalArgumentException ex) {
            throw new AppException("OFFLINE_COMMAND_INVALID",
                    "Trường dữ liệu lệnh offline không phải UUID hợp lệ: " + key,
                    HttpStatus.BAD_REQUEST);
        }
    }

    /** One attendance-mark item queued for {@link #syncOfflineAttendanceRecordsBatch}, tagging
     * whether it came from a plain {@code records[]} entry ({@code command == null}) or an
     * {@code ATTENDANCE_MARK} command (so its result can also be folded into commandResults). */
    private record AttendanceMarkEntry(
            OfflineSyncRequest.RecordItem item,
            String type,
            OfflineSyncRequest.CommandItem command) {
    }

    /**
     * Same validate-then-write semantics as the old per-item {@code syncOfflineAttendanceRecord}
     * (session-match, not-CLOSED, no stale-version conflict, then write), but processes the whole
     * batch in two passes instead of one full round-trip chain per item:
     * <ol>
     *   <li>Validate every entry, using per-session caches (status/checkpoint/roster-membership
     *       fetched once per DISTINCT session in the batch, not once per record) so records
     *       sharing a session — the common case, since offline sync usually carries one session's
     *       backlog — don't re-query facts about that session over and over.</li>
     *   <li>Batch-write every entry that passed validation in one SQL round trip
     *       ({@link AttendanceSessionJdbcRepository#batchUpsertAttendanceRecordOverride}), then
     *       build each SYNCED result directly from what was just written instead of re-fetching it
     *       (the old code called {@code findCurrentAttendanceRecord} again right after writing).</li>
     * </ol>
     * Entries that fail validation get exactly the same CONFLICT result as before and are never
     * added to the write batch — a constraint violation from an entry that shouldn't have been
     * writable is not an expected/handled case here, same as it already wasn't for the old
     * single-row form (see the repository method's javadoc for why batching only the WRITE step,
     * after validation, doesn't reintroduce "one bad record fails the whole batch").
     */
    private List<OfflineSyncResponse.RecordResult> syncOfflineAttendanceRecordsBatch(
            UUID actorId, List<AttendanceMarkEntry> entries) {
        if (entries.isEmpty()) {
            return List.of();
        }
        rejectSchoolRepOperate(actorId);

        Map<UUID, String> statusBySession = new HashMap<>();
        Map<UUID, UUID> checkpointBySession = new HashMap<>();
        Map<UUID, Set<UUID>> validRosterStudentsBySession = new HashMap<>();

        OfflineSyncResponse.RecordResult[] results = new OfflineSyncResponse.RecordResult[entries.size()];
        List<AttendanceSessionJdbcRepository.OverrideBatchRow> toWrite = new ArrayList<>();
        List<Integer> toWriteResultIndex = new ArrayList<>();

        for (int i = 0; i < entries.size(); i++) {
            OfflineSyncRequest.RecordItem item = entries.get(i).item();
            String type = entries.get(i).type();
            UUID sessionId = item.attendanceSessionId();

            int sessionMatch = sessionRepository.countSessionMatchingPlanItem(sessionId, item.planItemId());
            if (sessionMatch == 0) {
                throw new AppException("ATT_PLAN_ITEM_MISMATCH",
                        "Bản ghi offline không khớp với hoạt động điểm danh",
                        HttpStatus.BAD_REQUEST);
            }

            String status = statusBySession.computeIfAbsent(sessionId, this::sessionStatus);
            UUID checkpointId = checkpointBySession.computeIfAbsent(
                    sessionId, id -> resolveRecordCheckpointId(id, null));

            if ("CLOSED".equals(status)) {
                Map<String, Object> conflictPayload = new LinkedHashMap<>();
                conflictPayload.put("checkpointId", checkpointId);
                conflictPayload.put("rosterStudentId", item.rosterStudentId());
                conflictPayload.put("recordedAt", item.recordedAt());
                writeAudit(sessionId, checkpointId, item.rosterStudentId(), actorId,
                        "OFFLINE_SYNC_CONFLICT", item.reason(), conflictPayload);
                results[i] = new OfflineSyncResponse.RecordResult(
                        sessionId, item.rosterStudentId(), "CONFLICT", item.clientMutationId(), type,
                        "CONFLICT_SESSION_CLOSED", null, null, Map.of("sessionStatus", status));
                continue;
            }
            if (!"OPEN".equals(status)) {
                // Mirrors overrideRecord()'s assertSessionOpen() for any status besides OPEN/CLOSED
                // (there isn't one today, but this keeps the same hard-fail behavior if that ever
                // changes, instead of silently treating an unknown status as writable).
                throw new AppException("ATT-003", "Phiên điểm danh đã đóng", HttpStatus.CONFLICT);
            }

            Set<UUID> validRosterStudents = validRosterStudentsBySession.computeIfAbsent(sessionId, id -> {
                Set<UUID> rosterStudentIds = entries.stream()
                        .map(AttendanceMarkEntry::item)
                        .filter(candidate -> id.equals(candidate.attendanceSessionId()))
                        .map(OfflineSyncRequest.RecordItem::rosterStudentId)
                        .collect(Collectors.toSet());
                return sessionRepository.filterRosterStudentsInSession(id, rosterStudentIds);
            });
            if (!validRosterStudents.contains(item.rosterStudentId())) {
                throw new AppException("ATT-002", "Không tìm thấy học sinh này trong phiên điểm danh",
                        HttpStatus.NOT_FOUND);
            }

            // Only fetched when the client actually sent a baseVersion/serverUpdatedAt to diff
            // against — with neither, hasServerChangedSinceClientBase(...) always short-circuits
            // to false anyway (see its own null check), so the old code's unconditional fetch here
            // was wasted work whenever the item carried no base version at all (the common case for
            // a mark that was only ever created offline, never previously synced).
            if (hasClientBaseVersion(item)) {
                // Direct repository call (not the findCurrentAttendanceRecord(sessionId, studentId)
                // service wrapper) since checkpointId is already known from the per-session cache
                // above — the wrapper would otherwise re-resolve it with its own redundant query.
                AttendanceRecordSnapshot currentRecord = sessionRepository.findCurrentAttendanceRecord(
                        sessionId, item.rosterStudentId(), checkpointId);
                if (hasServerChangedSinceClientBase(item, currentRecord)) {
                    results[i] = new OfflineSyncResponse.RecordResult(
                            sessionId, item.rosterStudentId(), "CONFLICT", item.clientMutationId(), type,
                            "CONFLICT_RECORD_MODIFIED", currentRecord.serverVersion(), currentRecord.updatedAt(),
                            toServerValue(currentRecord));
                    continue;
                }
            }

            String finalStatus = normalizeFinalStatus(item.finalStatus());
            String reason = StringUtils.hasText(item.reason()) ? item.reason().trim() : "Offline field sync";
            toWrite.add(new AttendanceSessionJdbcRepository.OverrideBatchRow(
                    sessionId, checkpointId, item.rosterStudentId(), finalStatus, reason, actorId));
            toWriteResultIndex.add(i);
        }

        if (!toWrite.isEmpty()) {
            sessionRepository.batchUpsertAttendanceRecordOverride(toWrite);
            Instant writtenAt = Instant.now();
            for (int k = 0; k < toWrite.size(); k++) {
                int i = toWriteResultIndex.get(k);
                AttendanceSessionJdbcRepository.OverrideBatchRow row = toWrite.get(k);
                OfflineSyncRequest.RecordItem item = entries.get(i).item();
                String type = entries.get(i).type();

                Map<String, Object> payload = Map.of(
                        "sessionId", row.sessionId(),
                        "checkpointId", row.checkpointId(),
                        "rosterStudentId", row.rosterStudentId(),
                        "finalStatus", row.finalStatus(),
                        "reason", row.reason(),
                        "actorId", actorId);
                writeAudit(row.sessionId(), row.checkpointId(), row.rosterStudentId(), actorId,
                        "RECORD_OVERRIDDEN", row.reason(), payload);
                kafkaEventPublisher.publishAttendanceEvent("RECORD_OVERRIDDEN", payload);

                AttendanceRecordSnapshot written = new AttendanceRecordSnapshot(
                        row.sessionId(), row.checkpointId(), row.rosterStudentId(),
                        row.finalStatus(), "MANUAL_OVERRIDE", row.reason(), writtenAt);
                results[i] = new OfflineSyncResponse.RecordResult(
                        row.sessionId(), row.rosterStudentId(), "SYNCED", item.clientMutationId(), type,
                        null, written.serverVersion(), written.updatedAt(), toServerValue(written));
            }
        }

        return List.of(results);
    }

    /**
     * Shape offline-sync conflicts previously produced by {@code AttendanceRecordSnapshot.toServerValue()}.
     * Kept in the service since the field naming targets the offline client's payload contract.
     */
    private Map<String, Object> toServerValue(AttendanceRecordSnapshot snapshot) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("attendanceSessionId", snapshot.sessionId());
        value.put("checkpointId", snapshot.checkpointId());
        value.put("rosterStudentId", snapshot.rosterStudentId());
        value.put("finalStatus", snapshot.finalStatus());
        value.put("method", snapshot.method());
        value.put("overrideReason", snapshot.overrideReason());
        value.put("updatedAt", snapshot.updatedAt());
        return value;
    }

    private OfflineSyncRequest.RecordItem attendanceRecordFromCommand(OfflineSyncRequest.CommandItem command) {
        OfflineSyncRequest.RecordItem payloadItem = objectMapper.convertValue(
                command.payload(),
                OfflineSyncRequest.RecordItem.class);
        return new OfflineSyncRequest.RecordItem(
                payloadItem.attendanceSessionId(),
                payloadItem.planItemId(),
                payloadItem.rosterStudentId(),
                payloadItem.finalStatus(),
                payloadItem.recordedAt(),
                payloadItem.reason(),
                payloadItem.clientMutationId() == null ? command.clientMutationId() : payloadItem.clientMutationId(),
                payloadItem.baseVersion() == null ? command.baseVersion() : payloadItem.baseVersion(),
                payloadItem.serverUpdatedAt() == null ? command.serverUpdatedAt() : payloadItem.serverUpdatedAt());
    }

    private String normalizeCommandType(String type) {
        return type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
    }


    private boolean hasClientBaseVersion(OfflineSyncRequest.RecordItem item) {
        return item.baseVersion() != null || item.serverUpdatedAt() != null;
    }

    private boolean hasServerChangedSinceClientBase(
            OfflineSyncRequest.RecordItem item,
            AttendanceRecordSnapshot currentRecord) {
        if (currentRecord == null || currentRecord.updatedAt() == null) {
            return false;
        }
        Instant clientBase = item.serverUpdatedAt() != null
                ? item.serverUpdatedAt()
                : Instant.ofEpochMilli(item.baseVersion());
        String desiredStatus = normalizeFinalStatus(item.finalStatus());
        return currentRecord.updatedAt().isAfter(clientBase)
                && !desiredStatus.equalsIgnoreCase(currentRecord.finalStatus());
    }

    private AttendanceRecordSnapshot findCurrentAttendanceRecord(UUID sessionId, UUID rosterStudentId) {
        UUID checkpointId = resolveRecordCheckpointId(sessionId, null);
        return sessionRepository.findCurrentAttendanceRecord(sessionId, rosterStudentId, checkpointId);
    }

    private List<UUID> resolveStudentVehicleFilters(
            List<UUID> actorVehicleIds,
            UUID operationVehicleId) {
        if (operationVehicleId != null) {
            if (!actorVehicleIds.isEmpty() && !actorVehicleIds.contains(operationVehicleId)) {
                // Prefer the actor's first assigned vehicle instead of hard-failing when
                // the client sent another bus from a shared/null-scoped plan item.
                return List.of(actorVehicleIds.get(0));
            }
            return List.of(operationVehicleId);
        }
        if (!actorVehicleIds.isEmpty()) {
            return actorVehicleIds;
        }
        return List.of();
    }

    /**
     * Chỉ cho thao tác trong đúng ngày đi — dùng cho hành động vận hành thật (chốt checkpoint,
     * mở phiên điểm danh).
     */
    private void ensureManagedActiveTour(UUID actorId, UUID tourId) {
        ensureManagedTour(actorId, tourId, 0);
    }

    /**
     * Nới tới cửa sổ "Sắp tới" ({@code upcomingAccessDays}, mặc định 30) cho màn đọc/chuẩn bị.
     * Phải khớp {@link #listUpcomingTours(UUID, int)}: dashboard đã hiện tour thì mở lịch trình /
     * danh sách HS / checkpoint được — nếu chỉ dùng prep-lead 7 ngày, tour D+12 hiện trên tab
     * nhưng bấm vào sẽ nhận "Không tìm thấy tour đang hoạt động".
     */
    private void ensureManagedTourInPrepWindow(UUID actorId, UUID tourId) {
        ensureManagedTour(actorId, tourId, upcomingAccessDays);
    }

    private void rejectSchoolRepOperate(UUID actorId) {
        if (schoolTourAccessService.isSchoolRepresentative(actorId) && !hasStaffAttendanceOverride()) {
            throw new AppException(
                    "ATT_SCHOOL_READ_ONLY",
                    "Đại diện trường chỉ được xem lịch sử điểm danh, không được thao tác phiên",
                    HttpStatus.FORBIDDEN);
        }
    }

    private void ensureManagedTour(UUID actorId, UUID tourId, int leadDays) {
        if (schoolTourAccessService.isSchoolRepresentative(actorId)) {
            if (!schoolTourAccessService.canAccessTourAsSchoolRep(actorId, tourId)) {
                throw new AppException("ATT-006", "Không tìm thấy tour đang hoạt động", HttpStatus.NOT_FOUND);
            }
            // Read paths already gate via school ownership; mutate paths call rejectSchoolRepOperate.
            if (sessionRepository.countSchoolRepAccessibleActiveTour(tourId, leadDays) == 0) {
                throw new AppException("ATT-006", "Không tìm thấy tour đang hoạt động", HttpStatus.NOT_FOUND);
            }
            return;
        }
        try {
            if (!sessionRepository.existsActiveTourForActor(actorId, tourId, leadDays)) {
                throw new AppException("ATT-006", "Không tìm thấy tour đang hoạt động", HttpStatus.NOT_FOUND);
            }
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("ATT-006", "Không tìm thấy tour đang hoạt động", HttpStatus.NOT_FOUND);
        }
    }

    private AttendanceRecordResponse loadRecord(UUID sessionId, UUID checkpointId, UUID rosterStudentId) {
        UUID fallbackCheckpointId = sessionRepository.hasAttendanceRecordCheckpointColumn()
                ? null
                : resolveRecordCheckpointId(sessionId, checkpointId);
        return sessionRepository.findAttendanceRecord(sessionId, checkpointId, rosterStudentId, fallbackCheckpointId);
    }

    private Map<String, Integer> summarize(UUID sessionId) {
        Map<String, Integer> summary = new LinkedHashMap<>();
        summary.put("total", 0);
        summary.put("present", 0);
        summary.put("absent", 0);
        summary.put("late", 0);
        summary.put("pending", 0);
        summary.put("overridden", 0);
        for (Map<String, Object> row : sessionRepository.queryStatusCounts(sessionId)) {
            int count = ((Number) row.get("count")).intValue();
            int overridden = ((Number) row.get("overridden")).intValue();
            summary.computeIfPresent("total", (key, value) -> value + count);
            summary.put(String.valueOf(row.get("final_status")).toLowerCase(Locale.ROOT), count);
            summary.computeIfPresent("overridden", (key, value) -> value + overridden);
        }
        return summary;
    }

    private void assertSessionOpen(UUID sessionId) {
        String status = sessionStatus(sessionId);
        if (!"OPEN".equals(status)) {
            throw new AppException("ATT-003", "Phiên điểm danh đã đóng", HttpStatus.CONFLICT);
        }
    }

    private String sessionStatus(UUID sessionId) {
        try {
            return sessionRepository.findSessionStatus(sessionId);
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("ATT-001", "Không tìm thấy phiên điểm danh", HttpStatus.NOT_FOUND);
        }
    }

    private void ensureRosterStudentInSession(UUID sessionId, UUID rosterStudentId) {
        if (sessionRepository.countRosterStudentInSession(sessionId, rosterStudentId) == 0) {
            throw new AppException("ATT-002", "Không tìm thấy học sinh này trong phiên điểm danh", HttpStatus.NOT_FOUND);
        }
    }

    private String normalizeSessionType(String sessionType) {
        String normalized = StringUtils.hasText(sessionType) ? sessionType.trim().toUpperCase(Locale.ROOT) : "FACE";
        if (!List.of("FACE", "MANUAL", "MIXED").contains(normalized)) {
            throw new AppException("ATT-006", "Loại phiên điểm danh không hợp lệ", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private String normalizeFinalStatus(String finalStatus) {
        String normalized = finalStatus == null ? "" : finalStatus.trim().toUpperCase(Locale.ROOT);
        if ("LATE".equals(normalized)) {
            normalized = "ABSENT";
        }
        if (!VALID_FINAL_STATUSES.contains(normalized) || "PENDING".equals(normalized)) {
            throw new AppException("ATT-007", "Trạng thái điểm danh không hợp lệ", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    // Package-private (not private): unit-tested directly (AttendanceSessionServiceAuditTest) without
    // needing to mock the huge dependency graph of a full public entry point like startSession().
    void writeAudit(UUID sessionId, UUID checkpointId, UUID rosterStudentId, UUID actorId, String action, String reason, Object payload) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sessionId", sessionId);
        if (checkpointId != null) {
            body.put("checkpointId", checkpointId);
        }
        if (rosterStudentId != null) {
            body.put("rosterStudentId", rosterStudentId);
        }
        if (payload != null) {
            body.put("detail", payload);
        }
        AuditLog log = AuditLog.of("ATTENDANCE", action, actorId, sessionId, "ATTENDANCE_SESSION");
        log.setReason(reason);
        log.setPayload(body);
        auditLogRepository.save(log);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new AppException("ATT-008", "Không xử lý được dữ liệu điểm danh", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private UUID resolveRecordCheckpointId(UUID sessionId, UUID requestedCheckpointId) {
        if (requestedCheckpointId != null) {
            return requestedCheckpointId;
        }
        try {
            UUID checkpointId = sessionRepository.findSessionOperationCheckpointId(sessionId);
            if (checkpointId != null) {
                return checkpointId;
            }
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("ATT-001", "Không tìm thấy phiên điểm danh", HttpStatus.NOT_FOUND);
        }
        throw new AppException("ATT-009", "Cần checkpoint cho bản ghi điểm danh", HttpStatus.BAD_REQUEST);
    }

    private void ensureCanViewAttendanceHistory(UUID actorId, UUID tourId) {
        if (hasStaffAttendanceOverride()) {
            if (sessionRepository.countActiveOperationPlan(tourId) == 0) {
                throw new AppException("ATT-006", "Không tìm thấy tour đang hoạt động", HttpStatus.NOT_FOUND);
            }
            return;
        }
        if (schoolTourAccessService.canAccessTourAsSchoolRep(actorId, tourId)) {
            return;
        }
        ensureManagedTourInPrepWindow(actorId, tourId);
    }

    private ActiveAttendanceTourResponse loadTourMeta(UUID actorId, UUID tourId) {
        List<ActiveAttendanceTourResponse> rows = sessionRepository.loadGuideTourMeta(
                actorId, tourId, hasStaffAttendanceOverride(), isSchoolRep(actorId));
        if (rows.isEmpty()) {
            throw new AppException("ATT-006", "Không tìm thấy tour đang hoạt động", HttpStatus.NOT_FOUND);
        }
        return rows.get(0);
    }

    private boolean belongsToHistoryRoster(
            HistoryStudentRow student,
            UUID activityVehicleId,
            Set<UUID> sessionVehicleIds) {
        if (activityVehicleId != null) {
            return activityVehicleId.equals(student.operationVehicleId());
        }
        if (!sessionVehicleIds.isEmpty()) {
            return student.operationVehicleId() != null
                    && sessionVehicleIds.contains(student.operationVehicleId());
        }
        return true;
    }

    private TourAttendanceHistoryResponse.StudentHistory toStudentHistory(
            HistoryStudentRow student,
            HistoryRecordRow record) {
        String status = record == null || !StringUtils.hasText(record.status()) ? "PENDING" : record.status();
        boolean pending = "PENDING".equalsIgnoreCase(status);
        // Decrypt outside JDBC — the resolver mirrors the entity's @Convert behavior for raw rows.
        String fullName = rosterStudentNameResolver.resolve(
                student.fullNameEncrypted(),
                student.fullNameMasked(),
                student.rowNumber());
        return new TourAttendanceHistoryResponse.StudentHistory(
                student.rosterStudentId(),
                student.studentCode(),
                fullName,
                student.className(),
                student.gender(),
                student.operationVehicleId(),
                student.vehicleLabel(),
                status,
                record == null ? null : record.method(),
                record == null ? null : record.confidence(),
                pending ? null : (record == null ? null : record.recordedAt()),
                pending ? null : (record == null ? null : record.markedByAccountId()),
                pending ? null : (record == null ? null : record.markedByName()),
                record == null ? null : record.overrideReason(),
                pending ? null : (record == null ? null : record.overriddenAt()),
                record == null ? null : record.sessionId(),
                record == null ? null : record.sessionName());
    }

    private Map<String, Integer> summarizeStudents(List<TourAttendanceHistoryResponse.StudentHistory> students) {
        Map<String, Integer> summary = new LinkedHashMap<>();
        summary.put("total", students.size());
        summary.put("present", 0);
        summary.put("absent", 0);
        summary.put("late", 0);
        summary.put("pending", 0);
        for (TourAttendanceHistoryResponse.StudentHistory student : students) {
            String status = student.status() == null ? "PENDING" : student.status().toUpperCase(Locale.ROOT);
            if ("LATE".equals(status)) {
                status = "ABSENT";
            }
            String key = switch (status) {
                case "PRESENT" -> "present";
                case "ABSENT" -> "absent";
                default -> "pending";
            };
            summary.computeIfPresent(key, (ignored, value) -> value + 1);
        }
        return summary;
    }

    private record OfflineCheckpointCompletePayload(
            UUID tourId,
            UUID operationVehicleId,
            UUID checkpointId) {
    }
}
