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
import com.ventourkids.features.attendance.dto.PreTripChecklistItemResponse;
import com.ventourkids.features.attendance.dto.PreTripChecklistResponse;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionRequest;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.TourAttendanceHistoryResponse;
import com.ventourkids.features.attendance.dto.UpdatePreTripChecklistRequest;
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
import com.ventourkids.management.operationplan.entity.OperationPrepTaskCategory;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskItem;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskSource;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.service.OperationPlanStateMachine;
import com.ventourkids.management.operationplan.service.OperationPlanTransitionEvent;
import com.ventourkids.management.operationplan.service.OperationPlanExecutionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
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

    private final JdbcTemplate jdbcTemplate;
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
    /** CONFIRMED tours with desired_tour_date in [today, today+N] appear on GV/HDV dashboards for pre-trip prep (face enroll). */
    private final int prepLeadDays;

    public AttendanceSessionService(
            JdbcTemplate jdbcTemplate,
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
            @Value("${app.face-enrollment.prep-lead-days:7}") int prepLeadDays) {
        this.rosterStudentNameResolver = rosterStudentNameResolver;
        this.jdbcTemplate = jdbcTemplate;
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
    }

    private static final String GUIDE_TOUR_SELECT = """
                SELECT
                    op.id AS tour_id,
                    COALESCE(tp.name, 'Booking ' || left(b.id::text, 8)) AS tour_name,
                    b.status AS booking_status,
                    op.status AS operation_plan_status,
                    tcc.status AS closing_checklist_status,
                    CASE
                        WHEN op.status = 'COMPLETED' THEN op.updated_at
                        ELSE tcc.completed_at
                    END AS completed_at,
                    b.desired_tour_date,
                    COALESCE(b.school_id, srp.school_id) AS school_id,
                    s.name AS school_name,
                    count(DISTINCT brs.id)::int AS roster_count
                FROM operation_plans op
                JOIN bookings b
                    ON b.id = op.booking_id
                LEFT JOIN user_profiles srp
                    ON srp.id = b.school_representative_profile_id
                LEFT JOIN schools s
                    ON s.id = COALESCE(b.school_id, srp.school_id)
                LEFT JOIN tour_packages tp
                    ON tp.id = b.tour_package_id
                LEFT JOIN tour_closing_checklists tcc
                    ON tcc.operation_plan_id = op.id
                LEFT JOIN booking_roster_students brs
                    ON brs.operation_plan_id = op.id
                   AND brs.roster_status = 'ACTIVE'
                """;

    private static final String GUIDE_ASSIGNMENT_FILTER = """
                  AND (
                      EXISTS (
                          SELECT 1
                          FROM user_profiles guide
                          JOIN operation_vehicles ov
                            ON ov.tour_guide_profile_id = guide.id
                           AND ov.operation_plan_id = op.id
                          WHERE guide.account_id = ?
                            AND guide.role_type = 'TOUR_GUIDE'
                            AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying bra
                          JOIN user_profiles guide
                            ON guide.id = bra.user_profile_id
                          WHERE bra.operation_plan_id = op.id
                            AND bra.participant_role = 'TOUR_GUIDE'
                            AND bra.roster_status = 'ACTIVE'
                            AND bra.operation_vehicle_id IS NOT NULL
                            AND guide.account_id = ?
                            AND guide.role_type = 'TOUR_GUIDE'
                            AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM jsonb_array_elements(COALESCE(op.staff, '[]'::jsonb)) staff_entry
                          WHERE (NULLIF(staff_entry->>'accountId', ''))::uuid = ?
                            AND COALESCE((staff_entry->>'active')::boolean, true)
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying accompanying
                          WHERE accompanying.operation_plan_id = op.id
                            AND accompanying.account_id = ?
                            AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                            AND accompanying.roster_status = 'ACTIVE'
                      )
                  )
                """;

    private static final String SCHOOL_ASSIGNMENT_FILTER = """
                  AND EXISTS (
                      SELECT 1
                      FROM user_profiles actor_srp
                      WHERE actor_srp.account_id = ?
                        AND actor_srp.role_type = 'SCHOOL_REP'
                        AND actor_srp.school_id = COALESCE(b.school_id, srp.school_id)
                  )
                """;

    private static final String GUIDE_TOUR_GROUP_BY = """
                GROUP BY op.id, b.id, tp.name, b.status, op.status, tcc.status, tcc.completed_at,
                         op.updated_at, b.desired_tour_date, COALESCE(b.school_id, srp.school_id), s.name
                """;

    @Transactional(readOnly = true)
    public List<ActiveAttendanceTourResponse> listActiveTours(UUID actorId) {
        // Operational window: running today / in progress. Completed tours go to listTourHistory.
        // Prep beyond today lives in listUpcomingTours.
        String assignmentFilter = assignmentFilterFor(actorId);
        Object[] args = assignmentArgs(actorId);
        return queryGuideTours("""
                WHERE op.status <> 'CANCELLED'
                  AND op.status <> 'COMPLETED'
                  AND (
                      b.status = 'ONGOING'
                      OR op.status = 'IN_PROGRESS'
                      OR (
                          b.status = 'CONFIRMED'
                          AND b.desired_tour_date = current_date
                      )
                  )
                """ + assignmentFilter + GUIDE_TOUR_GROUP_BY + """
                ORDER BY
                    b.desired_tour_date ASC,
                    tour_name ASC
                """,
                args);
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
        String assignmentFilter = assignmentFilterFor(actorId);
        Object[] assignmentArgs = assignmentArgs(actorId);
        Object[] args = new Object[1 + assignmentArgs.length];
        args[0] = window;
        System.arraycopy(assignmentArgs, 0, args, 1, assignmentArgs.length);
        return queryGuideTours("""
                WHERE op.status = 'READY'
                  AND b.status = 'CONFIRMED'
                  AND b.desired_tour_date > current_date
                  AND b.desired_tour_date <= current_date + ?
                """ + assignmentFilter + GUIDE_TOUR_GROUP_BY + """
                ORDER BY b.desired_tour_date ASC, tour_name ASC
                """,
                args);
    }

    /**
     * Completed tours assigned to the actor within the last {@code days} days.
     */
    @Transactional(readOnly = true)
    public List<ActiveAttendanceTourResponse> listTourHistory(UUID actorId, int days) {
        int window = Math.max(1, Math.min(days, 365));
        String assignmentFilter = assignmentFilterFor(actorId);
        Object[] assignmentArgs = assignmentArgs(actorId);
        Object[] args = new Object[1 + assignmentArgs.length];
        args[0] = window;
        System.arraycopy(assignmentArgs, 0, args, 1, assignmentArgs.length);
        return queryGuideTours("""
                WHERE op.status = 'COMPLETED'
                  AND op.updated_at >= now() - make_interval(days => ?)
                """ + assignmentFilter + GUIDE_TOUR_GROUP_BY + """
                ORDER BY op.updated_at DESC, tour_name ASC
                """,
                args);
    }

    private String assignmentFilterFor(UUID actorId) {
        return schoolTourAccessService.isSchoolRepresentative(actorId)
                ? SCHOOL_ASSIGNMENT_FILTER
                : GUIDE_ASSIGNMENT_FILTER;
    }

    private Object[] assignmentArgs(UUID actorId) {
        if (schoolTourAccessService.isSchoolRepresentative(actorId)) {
            return new Object[]{actorId};
        }
        return new Object[]{actorId, actorId, actorId, actorId};
    }

    private List<ActiveAttendanceTourResponse> queryGuideTours(String whereAndOrder, Object... args) {
        return jdbcTemplate.query(
                GUIDE_TOUR_SELECT + whereAndOrder,
                (rs, rowNum) -> mapGuideTourRow(rs),
                args);
    }

    private static ActiveAttendanceTourResponse mapGuideTourRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        String bookingStatus = rs.getString("booking_status");
        String planStatus = rs.getString("operation_plan_status");
        String closingStatus = rs.getString("closing_checklist_status");
        Instant completedAt = rs.getTimestamp("completed_at") != null
                ? rs.getTimestamp("completed_at").toInstant()
                : null;
        return new ActiveAttendanceTourResponse(
                rs.getObject("tour_id", UUID.class),
                rs.getString("tour_name"),
                resolveDisplayTourStatus(bookingStatus, planStatus, closingStatus),
                rs.getObject("desired_tour_date", LocalDate.class),
                rs.getObject("school_id", UUID.class),
                rs.getString("school_name"),
                rs.getInt("roster_count"),
                bookingStatus,
                planStatus,
                closingStatus,
                completedAt);
    }

    /**
     * Prefer closing checklist / operation plan over booking status so HDV chips
     * do not stay on CONFIRMED while the tour is already running or completed.
     */
    static String resolveDisplayTourStatus(String bookingStatus, String planStatus, String closingStatus) {
        if ("COMPLETED".equalsIgnoreCase(planStatus) || "COMPLETED".equalsIgnoreCase(closingStatus)) {
            return "COMPLETED";
        }
        if ("READY_TO_COMPLETE".equalsIgnoreCase(closingStatus)) {
            return "READY_TO_COMPLETE";
        }
        if (planStatus != null && !planStatus.isBlank()) {
            String plan = planStatus.trim().toUpperCase();
            if ("IN_PROGRESS".equals(plan) || "READY".equals(plan) || "APPROVED".equals(plan)
                    || "PLANNING".equals(plan) || "DRAFT".equals(plan)) {
                return plan;
            }
        }
        return bookingStatus != null && !bookingStatus.isBlank() ? bookingStatus.trim().toUpperCase() : "UNKNOWN";
    }

    @Transactional(readOnly = true)
    public List<ActiveAttendanceStudentResponse> listActiveTourStudents(
            UUID actorId,
            UUID tourId,
            UUID operationVehicleId) {
        ensureManagedTourInPrepWindow(actorId, tourId);
        List<UUID> actorVehicleIds = findActorVehicleIds(actorId, tourId);
        List<UUID> vehicleFilters = resolveStudentVehicleFilters(
                actorVehicleIds, operationVehicleId);
        // Giáo viên đi cùng đoàn phụ trách cả chuyến đi, không riêng xe mình: khi client
        // không chỉ định xe (màn đăng ký khuôn mặt) thì trả toàn bộ học sinh của tour.
        // Có chỉ định xe (màn điểm danh) thì vẫn lọc theo xe đó như cũ.
        if (operationVehicleId == null && isAccompanyingTeacher(actorId, tourId)) {
            vehicleFilters = List.of();
        }

        String groupColumn = rosterGroupColumn();
        String groupSelect = groupColumn == null
                ? "NULL::uuid AS class_id"
                : "brs.%s AS class_id".formatted(groupColumn);

        String vehicleJoin = vehicleFilters.isEmpty()
                ? """
                LEFT JOIN operation_vehicle_rosters ovr
                    ON ovr.roster_student_id = brs.id
                   AND ovr.active = true
                """
                : """
                JOIN operation_vehicle_rosters ovr
                    ON ovr.roster_student_id = brs.id
                   AND ovr.active = true
                """;

        String vehicleClause = vehicleFilters.isEmpty()
                ? ""
                : " AND ovr.operation_vehicle_id IN (%s)".formatted(
                        vehicleFilters.stream()
                                .map(id -> "?")
                                .collect(java.util.stream.Collectors.joining(", ")));

        List<Object> args = new ArrayList<>();
        args.add(tourId);
        args.addAll(vehicleFilters);

        return jdbcTemplate.query("""
                SELECT DISTINCT
                    brs.id AS roster_student_id,
                    brs.student_code_hash AS student_code,
                    brs.full_name_encrypted,
                    brs.full_name_masked,
                    brs.row_number,
                    NULL::date AS date_of_birth,
                    brs.gender,
                    %s,
                    brs.class_name,
                    ovr.operation_vehicle_id,
                    CASE
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                             AND NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label) || ' · ' || TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                            THEN TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label)
                        ELSE COALESCE(NULLIF(TRIM(ov.vehicle_type), ''), 'Xe')
                    END AS vehicle_label
                FROM booking_roster_students brs
                %s
                LEFT JOIN operation_vehicles ov ON ov.id = ovr.operation_vehicle_id
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  %s
                ORDER BY brs.class_name, brs.row_number
                """.formatted(groupSelect, vehicleJoin, vehicleClause),
                (rs, rowNum) -> new ActiveAttendanceStudentResponse(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("student_code"),
                        // Giải mã trong Java: JdbcTemplate không chạy @Convert của entity.
                        rosterStudentNameResolver.resolve(
                                rs.getString("full_name_encrypted"),
                                rs.getString("full_name_masked"),
                                (Integer) rs.getObject("row_number")),
                        rs.getObject("date_of_birth", LocalDate.class),
                        rs.getString("gender"),
                        rs.getObject("class_id", UUID.class),
                        rs.getString("class_name"),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label")),
                args.toArray());
    }

    @Transactional(readOnly = true)
    public List<ActiveAttendanceCheckpointResponse> listActiveTourCheckpoints(UUID actorId, UUID tourId) {
        ensureManagedTourInPrepWindow(actorId, tourId);
        return jdbcTemplate.query("""
                SELECT
                    i.id AS plan_item_id,
                    oc.id AS checkpoint_id,
                    i.title AS name,
                    i.sort_order,
                    oc.kind,
                    i.planned_start,
                    i.planned_end
                FROM operation_plan_items i
                JOIN operation_checkpoints oc ON oc.id = i.anchor_checkpoint_id
                WHERE i.operation_plan_id = ?
                  AND i.item_kind = 'ATTENDANCE'
                ORDER BY i.sort_order ASC, i.title ASC
                """,
                (rs, rowNum) -> new ActiveAttendanceCheckpointResponse(
                        rs.getObject("plan_item_id", UUID.class),
                        rs.getObject("checkpoint_id", UUID.class),
                        rs.getString("name"),
                        rs.getInt("sort_order"),
                        rs.getString("kind"),
                        rs.getTimestamp("planned_start") == null
                                ? null
                                : rs.getTimestamp("planned_start").toInstant(),
                        rs.getTimestamp("planned_end") == null
                                ? null
                                : rs.getTimestamp("planned_end").toInstant()),
                tourId);
    }

    @Transactional(readOnly = true)
    public ActiveAttendanceItineraryResponse getActiveTourItinerary(UUID actorId, UUID tourId) {
        ensureManagedTourInPrepWindow(actorId, tourId);
        List<ActiveAttendanceItineraryVehicleResponse> myVehicles = jdbcTemplate.query("""
                SELECT ov.id,
                       CASE
                       WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                            AND NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                           THEN TRIM(ov.external_label) || ' · ' || TRIM(ov.plate_number)
                       WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                           THEN TRIM(ov.plate_number)
                       WHEN NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                           THEN TRIM(ov.external_label)
                       ELSE COALESCE(NULLIF(TRIM(ov.vehicle_type), ''), 'Xe')
                   END AS label
                FROM operation_vehicles ov
                WHERE ov.operation_plan_id = ?
                  AND (
                      EXISTS (
                          SELECT 1
                          FROM user_profiles guide
                          WHERE guide.id = ov.tour_guide_profile_id
                            AND guide.account_id = ?
                            AND guide.role_type = 'TOUR_GUIDE'
                            AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying bra
                          LEFT JOIN user_profiles guide
                            ON guide.id = bra.user_profile_id
                          WHERE bra.operation_plan_id = ov.operation_plan_id
                            AND bra.operation_vehicle_id = ov.id
                            AND bra.participant_role = 'TOUR_GUIDE'
                            AND bra.roster_status = 'ACTIVE'
                            AND (
                                bra.account_id = ?
                                OR (
                                    guide.account_id = ?
                                    AND guide.role_type = 'TOUR_GUIDE'
                                    AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                                )
                            )
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying accompanying
                          WHERE accompanying.operation_plan_id = ov.operation_plan_id
                            AND accompanying.operation_vehicle_id = ov.id
                            AND accompanying.account_id = ?
                            AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                            AND accompanying.roster_status = 'ACTIVE'
                      )
                  )
                ORDER BY ov.created_at ASC
                """,
                (rs, rowNum) -> new ActiveAttendanceItineraryVehicleResponse(
                        rs.getObject("id", UUID.class),
                        rs.getString("label")),
                tourId,
                actorId,
                actorId,
                actorId,
                actorId);
        List<UUID> myVehicleIds = myVehicles.stream().map(ActiveAttendanceItineraryVehicleResponse::id).toList();

        String vehicleFilter = myVehicleIds.isEmpty()
                ? ""
                : """
                  AND (
                      i.operation_vehicle_id IS NULL
                      OR i.operation_vehicle_id IN (%s)
                  )
                  """.formatted(myVehicleIds.stream().map(id -> "?").collect(java.util.stream.Collectors.joining(", ")));

        List<Object> args = new ArrayList<>();
        args.add(tourId);
        args.addAll(myVehicleIds);

        UUID primaryVehicleId = myVehicleIds.isEmpty() ? null : myVehicleIds.get(0);
        CheckpointProgressResponse progress = primaryVehicleId == null
                ? null
                : checkpointProgressService.getProgress(tourId, primaryVehicleId);
        Map<UUID, CheckpointProgressResponse.CheckpointStopStatus> progressById = new LinkedHashMap<>();
        if (progress != null) {
            for (CheckpointProgressResponse.CheckpointStopStatus stop : progress.checkpoints()) {
                progressById.put(stop.id(), stop);
            }
        }

        List<ActiveAttendanceItineraryCheckpointResponse> checkpoints = jdbcTemplate.query("""
                SELECT
                    oc.id,
                    oc.sort_order,
                    oc.kind,
                    oc.activity_id,
                    oc.name,
                    oc.planned_start,
                    act.name AS activity_name,
                    dest.destination_name AS destination_name,
                    dest.id AS destination_id
                FROM operation_checkpoints oc
                LEFT JOIN activity_templates act ON act.id = oc.activity_id
                LEFT JOIN destinations dest ON dest.id = act.destination_id
                WHERE oc.operation_plan_id = ?
                ORDER BY oc.sort_order ASC, oc.name ASC
                """,
                (rs, rowNum) -> {
                    UUID checkpointId = rs.getObject("id", UUID.class);
                    CheckpointProgressResponse.CheckpointStopStatus stop = progressById.get(checkpointId);
                    return new ActiveAttendanceItineraryCheckpointResponse(
                            checkpointId,
                            rs.getInt("sort_order"),
                            rs.getString("kind"),
                            rs.getObject("activity_id", UUID.class),
                            rs.getString("name"),
                            rs.getTimestamp("planned_start") == null
                                    ? null
                                    : rs.getTimestamp("planned_start").toInstant(),
                            rs.getString("activity_name"),
                            rs.getString("destination_name"),
                            rs.getObject("destination_id", UUID.class),
                            stop == null ? "PENDING" : stop.status(),
                            stop == null ? null : stop.arrivedAt(),
                            stop == null ? null : stop.completedAt());
                },
                tourId);

        List<ActiveAttendanceItineraryItemResponse> rawItems = jdbcTemplate.query("""
                SELECT
                    i.id AS plan_item_id,
                    i.item_kind,
                    i.anchor_checkpoint_id AS checkpoint_id,
                    oc.name AS checkpoint_name,
                    oc.kind AS checkpoint_kind,
                    i.operation_vehicle_id,
                    CASE
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                             AND NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label) || ' · ' || TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                            THEN TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label)
                        ELSE COALESCE(NULLIF(TRIM(ov.vehicle_type), ''), 'Xe')
                    END AS vehicle_label,
                    i.title,
                    i.required,
                    i.planned_start,
                    i.planned_end,
                    i.sort_order,
                    COALESCE(i.activity_id, oc.activity_id) AS activity_id,
                    COALESCE(act.name, act_anchor.name) AS activity_name,
                    COALESCE(dest.destination_name, dest_anchor.destination_name) AS destination_name,
                    NULLIF(TRIM(i.attendance_config->>'legType'), '') AS leg_type
                FROM operation_plan_items i
                LEFT JOIN operation_checkpoints oc ON oc.id = i.anchor_checkpoint_id
                LEFT JOIN operation_vehicles ov ON ov.id = i.operation_vehicle_id
                LEFT JOIN activity_templates act ON act.id = i.activity_id
                LEFT JOIN destinations dest ON dest.id = act.destination_id
                LEFT JOIN activity_templates act_anchor ON act_anchor.id = oc.activity_id
                LEFT JOIN destinations dest_anchor ON dest_anchor.id = act_anchor.destination_id
                WHERE i.operation_plan_id = ?
                %s
                ORDER BY i.planned_start ASC NULLS LAST, i.sort_order ASC, i.title ASC
                """.formatted(vehicleFilter),
                (rs, rowNum) -> {
                    UUID planItemId = rs.getObject("plan_item_id", UUID.class);
                    String itemKind = rs.getString("item_kind");
                    UUID itemVehicleId = rs.getObject("operation_vehicle_id", UUID.class);
                    String executionStatus = operationPlanExecutionService.guideExecutionStatus(
                            itemKind, planItemId, itemVehicleId, myVehicleIds);
                    boolean completed = "COMPLETED".equals(executionStatus);
                    return new ActiveAttendanceItineraryItemResponse(
                            planItemId,
                            itemKind,
                            rs.getObject("checkpoint_id", UUID.class),
                            rs.getString("checkpoint_name"),
                            rs.getString("checkpoint_kind"),
                            itemVehicleId,
                            rs.getString("vehicle_label"),
                            rs.getString("title"),
                            rs.getBoolean("required"),
                            rs.getTimestamp("planned_start") == null
                                    ? null
                                    : rs.getTimestamp("planned_start").toInstant(),
                            rs.getTimestamp("planned_end") == null
                                    ? null
                                    : rs.getTimestamp("planned_end").toInstant(),
                            rs.getInt("sort_order"),
                            rs.getObject("activity_id", UUID.class),
                            rs.getString("activity_name"),
                            rs.getString("destination_name"),
                            executionStatus,
                            completed,
                            rs.getString("leg_type"));
                },
                args.toArray());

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
    public PreTripChecklistResponse getPreTripChecklist(UUID actorId, UUID tourId) {
        ensureManagedTourInPrepWindow(actorId, tourId);
        OperationPlan plan = getOperationPlanOrThrow(tourId);
        if (ensureDefaultPreTripTasks(plan)) {
            operationPlanRepository.save(plan);
        }
        return toPreTripChecklistResponse(plan);
    }

    @Transactional
    public PreTripChecklistResponse updatePreTripChecklist(
            UUID actorId,
            UUID tourId,
            UpdatePreTripChecklistRequest request) {
        ensureManagedTourInPrepWindow(actorId, tourId);
        OperationPlan plan = getOperationPlanOrThrow(tourId);
        ensureDefaultPreTripTasks(plan);
        Map<UUID, OperationPrepTaskItem> byId = new LinkedHashMap<>();
        for (OperationPrepTaskItem task : plan.getPrepTasks()) {
            if (task.getId() != null) {
                byId.put(task.getId(), task);
            }
        }
        Instant now = Instant.now();
        for (UpdatePreTripChecklistRequest.Item item : request.items()) {
            OperationPrepTaskItem task = byId.get(item.id());
            if (task == null) {
                throw new AppException("PRETRIP_TASK_NOT_FOUND", "Checklist item not found", HttpStatus.NOT_FOUND);
            }
            task.setStatus(item.checked() ? OperationPrepTaskStatus.DONE : OperationPrepTaskStatus.TODO);
            task.setNote(trimToNull(item.note()));
            task.setUpdatedAt(now);
        }

        if (request.confirm()) {
            List<String> missing = plan.getPrepTasks().stream()
                    .filter(OperationPrepTaskItem::isImportant)
                    .filter(task -> task.getStatus() != OperationPrepTaskStatus.DONE
                            && task.getStatus() != OperationPrepTaskStatus.NOT_APPLICABLE)
                    .map(OperationPrepTaskItem::getTitle)
                    .toList();
            if (!missing.isEmpty()) {
                throw new AppException("PRETRIP_REQUIRED_ITEMS_PENDING",
                        "Please complete all required checklist items before starting itinerary",
                        HttpStatus.CONFLICT);
            }
            plan.setPretripChecklistConfirmedAt(now);
            plan.setPretripChecklistConfirmedBy(actorId);
        } else if (!importantPreTripItemsDone(plan)) {
            plan.setPretripChecklistConfirmedAt(null);
            plan.setPretripChecklistConfirmedBy(null);
        }

        operationPlanRepository.save(plan);
        return toPreTripChecklistResponse(plan);
    }

    @Transactional
    public CompleteCheckpointResponse completeActiveTourCheckpoint(
            UUID actorId,
            UUID tourId,
            UUID operationVehicleId,
            UUID checkpointId) {
        ensureManagedActiveTour(actorId, tourId);
        List<UUID> actorVehicleIds = findActorVehicleIds(actorId, tourId);
        if (!actorVehicleIds.isEmpty() && !actorVehicleIds.contains(operationVehicleId)) {
            throw new AppException(
                    "ATT_VEHICLE_FORBIDDEN",
                    "You are not assigned to this vehicle",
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
        List<UUID> actorVehicleIds = findActorVehicleIds(actorId, tourId);
        if (!actorVehicleIds.isEmpty() && !actorVehicleIds.contains(operationVehicleId)) {
            throw new AppException("ATT_VEHICLE_FORBIDDEN", "You are not assigned to this vehicle", HttpStatus.FORBIDDEN);
        }
        return checkpointProgressService.recordManualArrival(
                actorId, tourId, operationVehicleId, checkpointId, request);
    }

    @Transactional(readOnly = true)
    public List<ActiveAttendanceSessionResponse> listActiveTourSessions(UUID actorId, UUID tourId) {
        ensureManagedTourInPrepWindow(actorId, tourId);
        String sessionNameSelect = hasAttendanceSessionNameColumn()
                ? "s.session_name"
                : "NULL::text";
        String planItemSelect = hasAttendanceSessionPlanItemColumn()
                ? "s.operation_plan_item_id"
                : "NULL::uuid";
        // Exposed so the mobile client can tell whether an OPEN session it finds for this
        // checkpoint actually belongs to the vehicle it currently has selected before silently
        // reusing it as "the" active session — see FaceVectorService.resolveOperationVehicleIdForSession
        // for the same source column used server-side during face-attendance capture.
        String vehicleSelect = hasAttendanceSessionVehicleColumn()
                ? "s.operation_vehicle_id"
                : "NULL::uuid";
        return jdbcTemplate.query("""
                SELECT
                    s.id AS session_id,
                    s.operation_checkpoint_id AS checkpoint_id,
                    %s AS plan_item_id,
                    %s AS operation_vehicle_id,
                    %s AS session_name,
                    s.session_type,
                    s.status,
                    s.started_at,
                    s.closed_at
                FROM attendance_sessions s
                WHERE s.tour_id = ?
                ORDER BY s.started_at DESC
                """.formatted(planItemSelect, vehicleSelect, sessionNameSelect),
                (rs, rowNum) -> {
                    UUID sessionId = rs.getObject("session_id", UUID.class);
                    Timestamp startedAt = rs.getTimestamp("started_at");
                    Timestamp closedAt = rs.getTimestamp("closed_at");
                    return new ActiveAttendanceSessionResponse(
                            sessionId,
                            rs.getObject("checkpoint_id", UUID.class),
                            rs.getObject("plan_item_id", UUID.class),
                            rs.getObject("operation_vehicle_id", UUID.class),
                            rs.getString("session_name"),
                            rs.getString("session_type"),
                            rs.getString("status"),
                            startedAt == null ? null : startedAt.toInstant(),
                            closedAt == null ? null : closedAt.toInstant(),
                            summarize(sessionId));
                },
                tourId);
    }

    @Transactional(readOnly = true)
    public TourAttendanceHistoryResponse getTourAttendanceHistory(
            UUID actorId, UUID tourId, UUID planItemId, UUID checkpointId) {
        ensureCanViewAttendanceHistory(actorId, tourId);
        ActiveAttendanceTourResponse tour = loadTourMeta(actorId, tourId);
        List<HistoryActivityRow> allActivities = loadHistoryActivities(tourId);
        List<HistorySessionRow> sessions = loadHistorySessions(tourId);
        List<HistoryStudentRow> roster = loadHistoryRoster(tourId);
        List<HistoryRecordRow> records = loadHistoryRecords(tourId);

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
                    "tourId does not match planItemId", HttpStatus.BAD_REQUEST);
        }
        if (request.checkpointId() != null && !checkpointId.equals(request.checkpointId())) {
            throw new AppException("ATT_PLAN_ITEM_MISMATCH",
                    "checkpointId does not match planItemId", HttpStatus.BAD_REQUEST);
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
            if (hasAnyFieldGrant(actorId, operationPlanId)) {
                throw new AppException(
                        "ATT_GRANT_REQUIRED",
                        "No active attendance grant for this vehicle",
                        HttpStatus.FORBIDDEN);
            }
        }

        if (operationVehicleId != null && hasAttendanceSessionVehicleColumn()) {
            UUID existingOpen = findOpenSession(
                    operationPlanId, checkpointId, operationVehicleId, planItemId);
            if (existingOpen != null) {
                Integer studentCount = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM attendance_records WHERE session_id = ?",
                        Integer.class,
                        existingOpen);
                return new StartAttendanceSessionResponse(
                        existingOpen,
                        checkpointId,
                        "OPEN",
                        studentCount == null ? 0 : studentCount,
                        OperationPlanExecutionService.scheduleWarning(
                                item.plannedStart(), item.plannedEnd(), Instant.now()));
            }
        }

        ensureRequiredVehicleInspectionConfirmed(operationPlanId, checkpointId, operationVehicleId);

        UUID sessionId = UUID.randomUUID();
        List<StudentRosterItem> students = operationVehicleId != null
                ? loadRosterByVehicle(operationPlanId, operationVehicleId)
                : loadRoster(operationPlanId, request.groupIds());
        UUID schoolId = students.isEmpty() ? null : students.get(0).schoolId();
        String sessionType = normalizeSessionType(request.sessionType());
        String studentColumn = attendanceRecordStudentColumn();
        boolean hasCheckpointColumn = hasAttendanceRecordCheckpointColumn();
        String recordColumns = hasCheckpointColumn
                ? "id, session_id, checkpoint_id, %s, final_status, method, created_at, updated_at".formatted(studentColumn)
                : "id, session_id, %s, final_status, method, created_at, updated_at".formatted(studentColumn);
        String recordValues = hasCheckpointColumn
                ? "?, ?, ?, ?, 'PENDING', 'MANUAL_REQUIRED', now(), now()"
                : "?, ?, ?, 'PENDING', 'MANUAL_REQUIRED', now(), now()";
        String conflictTarget = attendanceRecordConflictTarget(studentColumn);

        if (hasAttendanceSessionVehicleColumn()) {
            jdbcTemplate.update("""
                    INSERT INTO attendance_sessions
                        (id, tour_id, school_id, operation_checkpoint_id, operation_vehicle_id, operation_plan_item_id,
                         session_type, status, started_by, started_at, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, now(), now(), now())
                    """,
                    sessionId,
                    operationPlanId,
                    schoolId,
                    checkpointId,
                    operationVehicleId,
                    planItemId,
                    sessionType,
                    actorId);
        } else {
            jdbcTemplate.update("""
                    INSERT INTO attendance_sessions
                        (id, tour_id, school_id, operation_checkpoint_id, operation_plan_item_id, session_type, status, started_by, started_at, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?, now(), now(), now())
                    """,
                    sessionId,
                    operationPlanId,
                    schoolId,
                    checkpointId,
                    planItemId,
                    sessionType,
                    actorId);
        }

        for (StudentRosterItem student : students) {
            if (hasCheckpointColumn) {
                jdbcTemplate.update("""
                    INSERT INTO attendance_records
                        (%s)
                    VALUES (%s)
                    ON CONFLICT %s DO NOTHING
                    """.formatted(recordColumns, recordValues, conflictTarget),
                        UUID.randomUUID(),
                        sessionId,
                        checkpointId,
                        student.rosterStudentId());
            } else {
                jdbcTemplate.update("""
                    INSERT INTO attendance_records
                        (%s)
                    VALUES (%s)
                    ON CONFLICT %s DO NOTHING
                    """.formatted(recordColumns, recordValues, conflictTarget),
                        UUID.randomUUID(),
                sessionId,
                student.rosterStudentId());
            }
        }

        if (hasAttendanceSessionNameColumn() && StringUtils.hasText(request.sessionName())) {
            jdbcTemplate.update("""
                    UPDATE attendance_sessions
                    SET session_name = ?, updated_at = now()
                    WHERE id = ?
                    """,
                    request.sessionName().trim(),
                    sessionId);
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
            String kind = jdbcTemplate.queryForObject(
                    "SELECT kind FROM operation_checkpoints WHERE id = ?", String.class, checkpointId);
            if (!"PICKUP".equals(kind)) {
                return;
            }
            OperationPlan plan = operationPlanRepository.findById(operationPlanId).orElse(null);
            if (plan == null || plan.getStatus() != OperationPlanStatus.READY) {
                return;
            }
            LocalDate today = jdbcTemplate.queryForObject("SELECT current_date", LocalDate.class);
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

    private UUID findOpenSession(
            UUID tourId, UUID checkpointId, UUID operationVehicleId, UUID planItemId) {
        List<UUID> rows = jdbcTemplate.query("""
                SELECT id FROM attendance_sessions
                WHERE tour_id = ?
                  AND operation_checkpoint_id = ?
                  AND operation_vehicle_id = ?
                  AND operation_plan_item_id = ?
                  AND status = 'OPEN'
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                tourId, checkpointId, operationVehicleId, planItemId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private PlannedAttendanceItem loadPlannedAttendanceItem(
            UUID planItemId,
            UUID tourId,
            UUID checkpointId,
            UUID operationVehicleId) {
        if (planItemId != null) {
            try {
                return jdbcTemplate.queryForObject("""
                        SELECT id, operation_plan_id, anchor_checkpoint_id, planned_start, planned_end
                        FROM operation_plan_items
                        WHERE id = ? AND item_kind = 'ATTENDANCE'
                        """, this::mapPlannedAttendanceItem, planItemId);
            } catch (EmptyResultDataAccessException ignored) {
                throw new AppException(
                        "ATT_PLAN_ITEM_INVALID",
                        "Attendance plan item not found",
                        HttpStatus.NOT_FOUND);
            }
        }

        if (tourId != null && checkpointId != null) {
            List<PlannedAttendanceItem> matches = jdbcTemplate.query("""
                    SELECT id, operation_plan_id, anchor_checkpoint_id, planned_start, planned_end
                    FROM operation_plan_items
                    WHERE operation_plan_id = ?
                      AND anchor_checkpoint_id = ?
                      AND item_kind = 'ATTENDANCE'
                      AND (
                          ?::uuid IS NULL
                          OR operation_vehicle_id IS NULL
                          OR operation_vehicle_id = ?
                      )
                    ORDER BY
                      CASE WHEN operation_vehicle_id = ? THEN 0
                           WHEN operation_vehicle_id IS NULL THEN 1
                           ELSE 2 END,
                      ABS(EXTRACT(EPOCH FROM (COALESCE(planned_start, now()) - now()))) ASC,
                      sort_order ASC
                    LIMIT 1
                    """,
                    this::mapPlannedAttendanceItem,
                    tourId,
                    checkpointId,
                    operationVehicleId,
                    operationVehicleId,
                    operationVehicleId);
            if (!matches.isEmpty()) {
                return matches.get(0);
            }
        }

        throw new AppException(
                "ATT_PLAN_ITEM_INVALID",
                "Attendance plan item not found",
                HttpStatus.NOT_FOUND);
    }

    private PlannedAttendanceItem mapPlannedAttendanceItem(ResultSet rs, int rowNum) throws SQLException {
        return new PlannedAttendanceItem(
                rs.getObject("id", UUID.class),
                rs.getObject("operation_plan_id", UUID.class),
                rs.getObject("anchor_checkpoint_id", UUID.class),
                rs.getTimestamp("planned_start") == null
                        ? null : rs.getTimestamp("planned_start").toInstant(),
                rs.getTimestamp("planned_end") == null
                        ? null : rs.getTimestamp("planned_end").toInstant());
    }

    private void ensurePlanExecutable(UUID operationPlanId) {
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM operation_plans WHERE id = ?", String.class, operationPlanId);
        if (!List.of("READY", "IN_PROGRESS").contains(status)) {
            throw new AppException("ATT_PLAN_NOT_EXECUTABLE",
                    "Operation plan must be READY or IN_PROGRESS", HttpStatus.CONFLICT);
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
        String kind = jdbcTemplate.queryForObject(
                "SELECT kind FROM operation_checkpoints WHERE id = ?", String.class, checkpointId);
        if (!"PICKUP".equals(kind)) {
            return;
        }
        Integer unconfirmed = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_plan_items i
                WHERE i.operation_plan_id = ?
                  AND i.anchor_checkpoint_id = ?
                  AND i.item_kind = 'VEHICLE_INSPECTION'
                  AND i.required = true
                  AND (i.operation_vehicle_id IS NULL OR i.operation_vehicle_id = ?)
                  AND NOT (
                      jsonb_exists(coalesce(i.vehicle_inspection_config -> 'confirmations', '{}'::jsonb), 'ALL')
                      OR jsonb_exists(coalesce(i.vehicle_inspection_config -> 'confirmations', '{}'::jsonb), ?)
                  )
                """, Integer.class,
                operationPlanId, checkpointId, operationVehicleId, operationVehicleId.toString());
        if (unconfirmed != null && unconfirmed > 0) {
            throw new AppException("ATT_VEHICLE_INSPECTION_REQUIRED",
                    "Giáo viên chưa xác nhận kiểm tra tình trạng xe cho xe này — hoàn thành kiểm tra xe trước khi mở điểm danh.",
                    HttpStatus.CONFLICT);
        }
    }

    private void ensureVehicleOnPlan(UUID operationPlanId, UUID operationVehicleId) {
        if (operationVehicleId == null) {
            throw new AppException("ATT_VEHICLE_REQUIRED",
                    "operationVehicleId is required", HttpStatus.BAD_REQUEST);
        }
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_vehicles
                WHERE id = ? AND operation_plan_id = ?
                """, Integer.class, operationVehicleId, operationPlanId);
        if (count == null || count == 0) {
            throw new AppException("ATT_VEHICLE_INVALID",
                    "Vehicle does not belong to this operation plan", HttpStatus.BAD_REQUEST);
        }
    }

    private List<StudentRosterItem> loadRosterByVehicle(UUID tourId, UUID operationVehicleId) {
        return jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id, brs.school_id
                FROM operation_vehicle_rosters ovr
                JOIN booking_roster_students brs ON brs.id = ovr.roster_student_id
                WHERE ovr.operation_vehicle_id = ?
                  AND ovr.active = true
                  AND brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                ORDER BY brs.row_number ASC NULLS LAST
                """,
                (rs, rowNum) -> new StudentRosterItem(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("school_id", UUID.class)),
                operationVehicleId,
                tourId);
    }

    private boolean hasAttendanceSessionVehicleColumn() {
        return hasColumn("public", "attendance_sessions", "operation_vehicle_id");
    }

    private boolean hasAnyFieldGrant(UUID accountId, UUID tourId) {
        return !jdbcTemplate.query("""
                SELECT 1 FROM trip_field_grants
                WHERE account_id = ?
                  AND operation_plan_id = ?
                  AND status = 'ACTIVE'
                  AND expires_at > now()
                LIMIT 1
                """,
                (rs, rowNum) -> 1,
                accountId, tourId).isEmpty();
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
        String studentColumn = attendanceRecordStudentColumn();
        String checkpointSelect = hasAttendanceRecordCheckpointColumn()
                ? "r.checkpoint_id"
                : "s.operation_checkpoint_id";
        List<AttendanceSessionResultsResponse.RecordItem> records = jdbcTemplate.query("""
                SELECT
                    r.%1$s AS roster_student_id,
                    %2$s AS checkpoint_id,
                    brs.full_name_encrypted,
                    brs.full_name_masked,
                    brs.row_number,
                    r.final_status,
                    r.method,
                    r.confidence,
                    r.override_reason
                FROM attendance_records r
                JOIN attendance_sessions s
                    ON s.id = r.session_id
                LEFT JOIN booking_roster_students brs
                    ON brs.id = r.%1$s
                WHERE r.session_id = ?
                ORDER BY checkpoint_id ASC, brs.row_number ASC
                """.formatted(studentColumn, checkpointSelect),
                (rs, rowNum) -> new AttendanceSessionResultsResponse.RecordItem(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("checkpoint_id", UUID.class),
                        rosterStudentNameResolver.resolve(
                                rs.getString("full_name_encrypted"),
                                rs.getString("full_name_masked"),
                                (Integer) rs.getObject("row_number")),
                        rs.getString("final_status"),
                        rs.getString("method"),
                        rs.getBigDecimal("confidence"),
                        rs.getString("override_reason")),
                sessionId);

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
            throw new AppException("ATT-004", "Override reason is required", HttpStatus.BAD_REQUEST);
        }
        ensureRosterStudentInSession(sessionId, rosterStudentId);
        String studentColumn = attendanceRecordStudentColumn();
        UUID checkpointId = resolveRecordCheckpointId(sessionId, request.checkpointId());
        boolean hasCheckpointColumn = hasAttendanceRecordCheckpointColumn();
        String conflictTarget = attendanceRecordConflictTarget(studentColumn);

        if (hasCheckpointColumn) {
            jdbcTemplate.update("""
                INSERT INTO attendance_records
                    (id, session_id, checkpoint_id, %s, final_status, method, override_reason, overridden_by, overridden_at, recorded_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'MANUAL_OVERRIDE', ?, ?, now(), now(), now(), now())
                ON CONFLICT %s DO UPDATE SET
                    final_status = EXCLUDED.final_status,
                    method = 'MANUAL_OVERRIDE',
                    checkpoint_id = EXCLUDED.checkpoint_id,
                    override_reason = EXCLUDED.override_reason,
                    overridden_by = EXCLUDED.overridden_by,
                    overridden_at = now(),
                    recorded_at = now(),
                    updated_at = now()
                """.formatted(studentColumn, conflictTarget),
                    UUID.randomUUID(),
                    sessionId,
                    checkpointId,
                    rosterStudentId,
                    finalStatus,
                    request.reason().trim(),
                    actorId);
        } else {
            jdbcTemplate.update("""
                INSERT INTO attendance_records
                    (id, session_id, %s, final_status, method, override_reason, overridden_by, overridden_at, recorded_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'MANUAL_OVERRIDE', ?, ?, now(), now(), now(), now())
                ON CONFLICT %s DO UPDATE SET
                    final_status = EXCLUDED.final_status,
                    method = 'MANUAL_OVERRIDE',
                    override_reason = EXCLUDED.override_reason,
                    overridden_by = EXCLUDED.overridden_by,
                    overridden_at = now(),
                    recorded_at = now(),
                    updated_at = now()
                """.formatted(studentColumn, conflictTarget),
                    UUID.randomUUID(),
                    sessionId,
                    rosterStudentId,
                    finalStatus,
                    request.reason().trim(),
                    actorId);
        }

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
        jdbcTemplate.update("""
                UPDATE attendance_records
                SET final_status = 'ABSENT',
                    method = CASE
                        WHEN method = 'MANUAL_REQUIRED' THEN 'MANUAL_OVERRIDE'
                        ELSE method
                    END,
                    override_reason = COALESCE(override_reason, 'Auto absent when attendance session closed'),
                    overridden_by = COALESCE(overridden_by, ?),
                    overridden_at = COALESCE(overridden_at, now()),
                    recorded_at = COALESCE(recorded_at, now()),
                    updated_at = now()
                WHERE session_id = ?
                  AND final_status = 'PENDING'
                """,
                actorId,
                sessionId);

        Map<String, Integer> summary = summarize(sessionId);
        Instant closedAt = Instant.now();
        jdbcTemplate.update("""
                UPDATE attendance_sessions
                SET status = 'CLOSED', closed_by = ?, closed_at = ?, summary = ?::jsonb, updated_at = now()
                WHERE id = ?
                """,
                actorId,
                Timestamp.from(closedAt),
                toJson(summary),
                sessionId);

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

        if (request.records() != null) {
            for (OfflineSyncRequest.RecordItem item : request.records()) {
                OfflineSyncResponse.RecordResult result = syncOfflineAttendanceRecord(actorId, item, "ATTENDANCE_MARK");
                results.add(result);
                if ("SYNCED".equals(result.result())) {
                    synced++;
                } else {
                    conflicts++;
                }
            }
        }

        if (request.commands() != null) {
            for (OfflineSyncRequest.CommandItem command : request.commands()) {
                String type = normalizeCommandType(command.type());
                if ("ATTENDANCE_MARK".equals(type)) {
                    OfflineSyncRequest.RecordItem item = attendanceRecordFromCommand(command);
                    OfflineSyncResponse.RecordResult recordResult = syncOfflineAttendanceRecord(actorId, item, type);
                    results.add(recordResult);
                    if ("SYNCED".equals(recordResult.result())) {
                        synced++;
                        commandResults.add(OfflineSyncResponse.CommandResult.synced(command.clientMutationId(), type));
                    } else {
                        conflicts++;
                        commandResults.add(OfflineSyncResponse.CommandResult.conflict(
                                command.clientMutationId(),
                                type,
                                recordResult.conflictCode(),
                                recordResult.serverVersion(),
                                recordResult.serverUpdatedAt(),
                                recordResult.serverValue()));
                    }
                    continue;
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
                    "Offline command is missing required payload field: " + key,
                    HttpStatus.BAD_REQUEST);
        }
        try {
            return UUID.fromString(raw.toString());
        } catch (IllegalArgumentException ex) {
            throw new AppException("OFFLINE_COMMAND_INVALID",
                    "Offline command payload field is not a valid UUID: " + key,
                    HttpStatus.BAD_REQUEST);
        }
    }

    private OfflineSyncResponse.RecordResult syncOfflineAttendanceRecord(
            UUID actorId,
            OfflineSyncRequest.RecordItem item,
            String type) {
        Integer sessionMatch = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM attendance_sessions
                WHERE id = ? AND operation_plan_item_id = ?
                """, Integer.class, item.attendanceSessionId(), item.planItemId());
        if (sessionMatch == null || sessionMatch == 0) {
            throw new AppException("ATT_PLAN_ITEM_MISMATCH",
                    "Offline record does not match its attendance plan item",
                    HttpStatus.BAD_REQUEST);
        }

        String status = sessionStatus(item.attendanceSessionId());
        if ("CLOSED".equals(status)) {
            UUID checkpointId = resolveRecordCheckpointId(item.attendanceSessionId(), null);
            Map<String, Object> conflictPayload = new LinkedHashMap<>();
            conflictPayload.put("checkpointId", checkpointId);
            conflictPayload.put("rosterStudentId", item.rosterStudentId());
            conflictPayload.put("recordedAt", item.recordedAt());
            writeAudit(
                    item.attendanceSessionId(),
                    checkpointId,
                    item.rosterStudentId(),
                    actorId,
                    "OFFLINE_SYNC_CONFLICT",
                    item.reason(),
                    conflictPayload);
            return new OfflineSyncResponse.RecordResult(
                    item.attendanceSessionId(),
                    item.rosterStudentId(),
                    "CONFLICT",
                    item.clientMutationId(),
                    type,
                    "CONFLICT_SESSION_CLOSED",
                    null,
                    null,
                    Map.of("sessionStatus", status));
        }

        AttendanceRecordSnapshot currentRecord = findCurrentAttendanceRecord(
                item.attendanceSessionId(),
                item.rosterStudentId());
        if (hasClientBaseVersion(item) && hasServerChangedSinceClientBase(item, currentRecord)) {
            return new OfflineSyncResponse.RecordResult(
                    item.attendanceSessionId(),
                    item.rosterStudentId(),
                    "CONFLICT",
                    item.clientMutationId(),
                    type,
                    "CONFLICT_RECORD_MODIFIED",
                    currentRecord.serverVersion(),
                    currentRecord.updatedAt(),
                    currentRecord.toServerValue());
        }

        OverrideAttendanceRecordRequest overrideRequest = new OverrideAttendanceRecordRequest(
                item.finalStatus(),
                StringUtils.hasText(item.reason()) ? item.reason() : "Offline field sync",
                null);
        overrideRecord(actorId, item.attendanceSessionId(), item.rosterStudentId(), overrideRequest);
        AttendanceRecordSnapshot updatedRecord = findCurrentAttendanceRecord(
                item.attendanceSessionId(),
                item.rosterStudentId());
        return new OfflineSyncResponse.RecordResult(
                item.attendanceSessionId(),
                item.rosterStudentId(),
                "SYNCED",
                item.clientMutationId(),
                type,
                null,
                updatedRecord == null ? null : updatedRecord.serverVersion(),
                updatedRecord == null ? null : updatedRecord.updatedAt(),
                updatedRecord == null ? null : updatedRecord.toServerValue());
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
        String studentColumn = attendanceRecordStudentColumn();
        try {
            if (hasAttendanceRecordCheckpointColumn()) {
                UUID checkpointId = resolveRecordCheckpointId(sessionId, null);
                return jdbcTemplate.queryForObject("""
                        SELECT session_id, checkpoint_id, %1$s AS roster_student_id, final_status, method, override_reason, updated_at
                        FROM attendance_records
                        WHERE session_id = ? AND checkpoint_id = ? AND %1$s = ?
                        """.formatted(studentColumn),
                        (rs, rowNum) -> new AttendanceRecordSnapshot(
                                rs.getObject("session_id", UUID.class),
                                rs.getObject("checkpoint_id", UUID.class),
                                rs.getObject("roster_student_id", UUID.class),
                                rs.getString("final_status"),
                                rs.getString("method"),
                                rs.getString("override_reason"),
                                rs.getTimestamp("updated_at") == null ? null : rs.getTimestamp("updated_at").toInstant()),
                        sessionId,
                        checkpointId,
                        rosterStudentId);
            }
            UUID checkpointId = resolveRecordCheckpointId(sessionId, null);
            return jdbcTemplate.queryForObject("""
                    SELECT session_id, %1$s AS roster_student_id, final_status, method, override_reason, updated_at
                    FROM attendance_records
                    WHERE session_id = ? AND %1$s = ?
                    """.formatted(studentColumn),
                    (rs, rowNum) -> new AttendanceRecordSnapshot(
                            rs.getObject("session_id", UUID.class),
                            checkpointId,
                            rs.getObject("roster_student_id", UUID.class),
                            rs.getString("final_status"),
                            rs.getString("method"),
                            rs.getString("override_reason"),
                            rs.getTimestamp("updated_at") == null ? null : rs.getTimestamp("updated_at").toInstant()),
                    sessionId,
                    rosterStudentId);
        } catch (EmptyResultDataAccessException exception) {
            return null;
        }
    }

    private List<StudentRosterItem> loadRoster(UUID tourId, List<UUID> groupIds) {
        if (groupIds != null && !groupIds.isEmpty()) {
            String groupColumn = rosterGroupColumn();
            if (groupColumn == null) {
                return List.of();
            }
            String placeholders = String.join(",", groupIds.stream().map(id -> "?").toList());
            List<Object> params = new ArrayList<>();
            params.add(tourId);
            params.addAll(groupIds);
            return jdbcTemplate.query("""
                    SELECT DISTINCT
                        brs.id AS roster_student_id,
                        brs.school_id
                    FROM booking_roster_students brs
                    WHERE brs.operation_plan_id = ?
                      AND brs.%s IN (%s)
                      AND brs.roster_status = 'ACTIVE'
                    ORDER BY roster_student_id
                    """.formatted(groupColumn, placeholders),
                    (rs, rowNum) -> new StudentRosterItem(
                            rs.getObject("roster_student_id", UUID.class),
                            rs.getObject("school_id", UUID.class)),
                    params.toArray());
        }

        return jdbcTemplate.query("""
                SELECT DISTINCT
                    brs.id AS roster_student_id,
                    brs.school_id
                FROM booking_roster_students brs
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY roster_student_id
                """,
                (rs, rowNum) -> new StudentRosterItem(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("school_id", UUID.class)),
                tourId);
    }

    private List<UUID> findActorVehicleIds(UUID actorId, UUID tourId) {
        return jdbcTemplate.query("""
                SELECT ov.id
                FROM operation_vehicles ov
                WHERE ov.operation_plan_id = ?
                  AND (
                      EXISTS (
                          SELECT 1
                          FROM user_profiles guide
                          WHERE guide.id = ov.tour_guide_profile_id
                            AND guide.account_id = ?
                            AND guide.role_type = 'TOUR_GUIDE'
                            AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying bra
                          LEFT JOIN user_profiles guide
                            ON guide.id = bra.user_profile_id
                          WHERE bra.operation_plan_id = ov.operation_plan_id
                            AND bra.operation_vehicle_id = ov.id
                            AND bra.participant_role = 'TOUR_GUIDE'
                            AND bra.roster_status = 'ACTIVE'
                            AND (
                                bra.account_id = ?
                                OR (
                                    guide.account_id = ?
                                    AND guide.role_type = 'TOUR_GUIDE'
                                    AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                                )
                            )
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying accompanying
                          WHERE accompanying.operation_plan_id = ov.operation_plan_id
                            AND accompanying.operation_vehicle_id = ov.id
                            AND accompanying.account_id = ?
                            AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                            AND accompanying.roster_status = 'ACTIVE'
                      )
                  )
                ORDER BY ov.created_at ASC
                """,
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                tourId,
                actorId,
                actorId,
                actorId,
                actorId);
    }

    /**
     * Tài khoản có phải giáo viên/GVCN được phân công đi cùng chuyến đi này không.
     * Phạm vi của giáo viên là cả tour — trùng với quy tắc mà FaceVectorService
     * .hasAssignedTeacherFaceCaptureScope đang áp dụng cho việc đăng ký khuôn mặt.
     */
    private boolean isAccompanyingTeacher(UUID actorId, UUID tourId) {
        if (actorId == null || tourId == null) {
            return false;
        }
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM booking_roster_accompanying
                WHERE operation_plan_id = ?
                  AND account_id = ?
                  AND participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                  AND roster_status = 'ACTIVE'
                """,
                Integer.class,
                tourId,
                actorId);
        return count != null && count > 0;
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
     * Nới tới cửa sổ chuẩn bị ({@code prepLeadDays}) cho các màn đọc/chuẩn bị trước chuyến. Phải
     * khớp cửa sổ của {@link #listActiveTours(UUID)}: dashboard đã hiện tour thì mọi màn chuẩn bị
     * của tour đó phải mở được, nếu không HDV bấm vào đâu cũng nhận "Active tour not found".
     */
    private void ensureManagedTourInPrepWindow(UUID actorId, UUID tourId) {
        ensureManagedTour(actorId, tourId, prepLeadDays);
    }

    private void rejectSchoolRepOperate(UUID actorId) {
        if (schoolTourAccessService.isSchoolRepresentative(actorId) && !hasStaffAttendanceOverride()) {
            throw new AppException(
                    "ATT_SCHOOL_READ_ONLY",
                    "School representatives can view attendance history but cannot operate sessions",
                    HttpStatus.FORBIDDEN);
        }
    }

    private void ensureManagedTour(UUID actorId, UUID tourId, int leadDays) {
        if (schoolTourAccessService.isSchoolRepresentative(actorId)) {
            if (!schoolTourAccessService.canAccessTourAsSchoolRep(actorId, tourId)) {
                throw new AppException("ATT-006", "Active tour not found", HttpStatus.NOT_FOUND);
            }
            // Read paths already gate via school ownership; mutate paths call rejectSchoolRepOperate.
            Integer count = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*)
                    FROM operation_plans op
                    JOIN bookings b ON b.id = op.booking_id
                    WHERE op.id = ?
                      AND op.status <> 'CANCELLED'
                      AND (
                          b.status = 'ONGOING'
                          OR op.status = 'IN_PROGRESS'
                          OR (
                              b.status = 'CONFIRMED'
                              AND b.desired_tour_date >= current_date
                              AND b.desired_tour_date <= current_date + ?
                              AND op.status <> 'COMPLETED'
                          )
                          OR (
                              op.status = 'COMPLETED'
                              AND op.updated_at >= now() - interval '30 days'
                          )
                      )
                    """,
                    Integer.class,
                    tourId,
                    leadDays);
            if (count == null || count == 0) {
                throw new AppException("ATT-006", "Active tour not found", HttpStatus.NOT_FOUND);
            }
            return;
        }
        try {
            Boolean active = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1
                        FROM operation_plans op
                        JOIN bookings b ON b.id = op.booking_id
                        WHERE op.id = ?
                          AND op.status <> 'CANCELLED'
                          AND (
                              b.status = 'ONGOING'
                              OR op.status = 'IN_PROGRESS'
                              OR (
                                  b.status = 'CONFIRMED'
                                  AND b.desired_tour_date >= current_date
                                  AND b.desired_tour_date <= current_date + ?
                                  AND op.status <> 'COMPLETED'
                              )
                              OR (
                                  op.status = 'COMPLETED'
                                  AND op.updated_at >= now() - interval '30 days'
                              )
                          )
                          AND (
                              EXISTS (
                                  SELECT 1
                                  FROM user_profiles guide
                                  JOIN operation_vehicles ov
                                    ON ov.tour_guide_profile_id = guide.id
                                   AND ov.operation_plan_id = op.id
                                  WHERE guide.account_id = ?
                                    AND guide.role_type = 'TOUR_GUIDE'
                                    AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                              )
                              OR EXISTS (
                                  SELECT 1
                                  FROM booking_roster_accompanying bra
                                  JOIN user_profiles guide
                                    ON guide.id = bra.user_profile_id
                                  WHERE bra.operation_plan_id = op.id
                                    AND bra.participant_role = 'TOUR_GUIDE'
                                    AND bra.roster_status = 'ACTIVE'
                                    AND bra.operation_vehicle_id IS NOT NULL
                                    AND guide.account_id = ?
                                    AND guide.role_type = 'TOUR_GUIDE'
                                    AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                              )
                              OR EXISTS (
                                  SELECT 1
                                  FROM jsonb_array_elements(COALESCE(op.staff, '[]'::jsonb)) staff_entry
                                  WHERE (NULLIF(staff_entry->>'accountId', ''))::uuid = ?
                                    AND COALESCE((staff_entry->>'active')::boolean, true)
                              )
                              OR EXISTS (
                                  SELECT 1
                                  FROM booking_roster_accompanying accompanying
                                  WHERE accompanying.operation_plan_id = op.id
                                    AND accompanying.account_id = ?
                                    AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                                    AND accompanying.roster_status = 'ACTIVE'
                              )
                          )
                    )
                    """,
                    Boolean.class,
                    tourId,
                    leadDays,
                    actorId,
                    actorId,
                    actorId,
                    actorId);
            if (!Boolean.TRUE.equals(active)) {
                throw new AppException("ATT-006", "Active tour not found", HttpStatus.NOT_FOUND);
            }
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("ATT-006", "Active tour not found", HttpStatus.NOT_FOUND);
        }
    }

    private OperationPlan getOperationPlanOrThrow(UUID operationPlanId) {
        return operationPlanRepository.findById(operationPlanId)
                .orElseThrow(() -> new AppException("ATT-006", "Active tour not found", HttpStatus.NOT_FOUND));
    }

    private boolean ensureDefaultPreTripTasks(OperationPlan plan) {
        if (plan.getPrepTasks() != null && !plan.getPrepTasks().isEmpty()) {
            return false;
        }
        Instant now = Instant.now();
        List<OperationPrepTaskItem> defaults = new ArrayList<>();
        defaults.add(defaultPreTripTask("Xác nhận danh sách học sinh",
                "Đối chiếu roster đi tour, học sinh vắng/hủy và phân xe/nhóm.", OperationPrepTaskCategory.STAFF, true, now));
        defaults.add(defaultPreTripTask("Kiểm tra consent khuôn mặt",
                "Rà soát đồng thuận điểm danh khuôn mặt; GPS/media là điều khoản chuyến bắt buộc.", OperationPrepTaskCategory.MEDIA, true, now));
        defaults.add(defaultPreTripTask("Kiểm tra liên hệ phụ huynh",
                "Đảm bảo số liên hệ khẩn cấp của phụ huynh/người giám hộ đã sẵn sàng.", OperationPrepTaskCategory.STAFF, true, now));
        defaults.add(defaultPreTripTask("Rà soát ghi chú sức khỏe",
                "Kiểm tra dị ứng, thuốc, lưu ý sức khỏe hoặc yêu cầu chăm sóc đặc biệt.", OperationPrepTaskCategory.MEAL, true, now));
        defaults.add(defaultPreTripTask("Chuẩn bị dữ liệu offline",
                "Mở trước tour, roster, checkpoint và phiên điểm danh để thiết bị có cache.", OperationPrepTaskCategory.OTHER, true, now));
        defaults.add(defaultPreTripTask("Kiểm tra media và thiết bị",
                "Kiểm tra quyền camera, dung lượng máy, pin, mạng và thiết bị cần dùng trong tour.", OperationPrepTaskCategory.OTHER, false, now));
        plan.setPrepTasks(defaults);
        return true;
    }

    private OperationPrepTaskItem defaultPreTripTask(
            String title,
            String description,
            OperationPrepTaskCategory category,
            boolean important,
            Instant now) {
        OperationPrepTaskItem task = new OperationPrepTaskItem();
        task.setId(UUID.randomUUID());
        task.setTitle(title);
        task.setDescription(description);
        task.setCategory(category);
        task.setImportant(important);
        task.setSource(OperationPrepTaskSource.MANUAL);
        task.setStatus(OperationPrepTaskStatus.TODO);
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        return task;
    }

    private PreTripChecklistResponse toPreTripChecklistResponse(OperationPlan plan) {
        List<PreTripChecklistItemResponse> items = plan.getPrepTasks().stream()
                .sorted(Comparator.comparing(
                        OperationPrepTaskItem::getCreatedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::toPreTripChecklistItemResponse)
                .toList();
        return new PreTripChecklistResponse(
                plan.getId(),
                plan.getPretripChecklistConfirmedAt() != null,
                plan.getPretripChecklistConfirmedAt(),
                plan.getPretripChecklistConfirmedBy(),
                items);
    }

    private PreTripChecklistItemResponse toPreTripChecklistItemResponse(OperationPrepTaskItem task) {
        OperationPrepTaskStatus status = task.getStatus() == null ? OperationPrepTaskStatus.TODO : task.getStatus();
        return new PreTripChecklistItemResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getNote(),
                task.getCategory(),
                task.getQuantity(),
                task.isImportant(),
                status,
                status == OperationPrepTaskStatus.DONE || status == OperationPrepTaskStatus.NOT_APPLICABLE,
                task.getUpdatedAt());
    }

    private boolean importantPreTripItemsDone(OperationPlan plan) {
        return plan.getPrepTasks().stream()
                .filter(OperationPrepTaskItem::isImportant)
                .allMatch(task -> task.getStatus() == OperationPrepTaskStatus.DONE
                        || task.getStatus() == OperationPrepTaskStatus.NOT_APPLICABLE);
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private AttendanceRecordResponse loadRecord(UUID sessionId, UUID checkpointId, UUID rosterStudentId) {
        String studentColumn = attendanceRecordStudentColumn();
        if (hasAttendanceRecordCheckpointColumn()) {
            return jdbcTemplate.queryForObject("""
                SELECT session_id, checkpoint_id, %1$s AS roster_student_id, final_status, method, confidence, override_reason, recorded_at
                FROM attendance_records
                WHERE session_id = ? AND checkpoint_id = ? AND %1$s = ?
                """.formatted(studentColumn),
                    (rs, rowNum) -> new AttendanceRecordResponse(
                            rs.getObject("session_id", UUID.class),
                            rs.getObject("checkpoint_id", UUID.class),
                            rs.getObject("roster_student_id", UUID.class),
                            rs.getString("final_status"),
                            rs.getString("method"),
                            rs.getBigDecimal("confidence"),
                            rs.getString("override_reason"),
                            rs.getTimestamp("recorded_at") == null ? null : rs.getTimestamp("recorded_at").toInstant()),
                    sessionId,
                    checkpointId,
                    rosterStudentId);
        }

        UUID sessionCheckpointId = resolveRecordCheckpointId(sessionId, checkpointId);
        return jdbcTemplate.queryForObject("""
                SELECT session_id, %1$s AS roster_student_id, final_status, method, confidence, override_reason, recorded_at
                FROM attendance_records
                WHERE session_id = ? AND %1$s = ?
                """.formatted(studentColumn),
                (rs, rowNum) -> new AttendanceRecordResponse(
                        rs.getObject("session_id", UUID.class),
                        sessionCheckpointId,
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("final_status"),
                        rs.getString("method"),
                        rs.getBigDecimal("confidence"),
                        rs.getString("override_reason"),
                        rs.getTimestamp("recorded_at") == null ? null : rs.getTimestamp("recorded_at").toInstant()),
                sessionId,
                rosterStudentId);
    }

    private Map<String, Integer> summarize(UUID sessionId) {
        Map<String, Integer> summary = new LinkedHashMap<>();
        summary.put("total", 0);
        summary.put("present", 0);
        summary.put("absent", 0);
        summary.put("late", 0);
        summary.put("pending", 0);
        summary.put("overridden", 0);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT final_status, count(*) AS count, count(overridden_by) AS overridden
                FROM attendance_records
                WHERE session_id = ?
                GROUP BY final_status
                """,
                sessionId);
        for (Map<String, Object> row : rows) {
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
            throw new AppException("ATT-003", "Attendance session is already closed", HttpStatus.CONFLICT);
        }
    }

    private String sessionStatus(UUID sessionId) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT status FROM attendance_sessions WHERE id = ?",
                    String.class,
                    sessionId);
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("ATT-001", "Attendance session not found", HttpStatus.NOT_FOUND);
        }
    }

    private void ensureRosterStudentInSession(UUID sessionId, UUID rosterStudentId) {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT count(*)
                FROM attendance_sessions session_row
                JOIN booking_roster_students brs
                  ON brs.operation_plan_id = session_row.tour_id
                WHERE session_row.id = ?
                  AND brs.id = ?
                  AND brs.roster_status = 'ACTIVE'
                """,
                Integer.class,
                sessionId,
                rosterStudentId);
        if (count == null || count == 0) {
            throw new AppException("ATT-002", "Roster student not found in attendance session", HttpStatus.NOT_FOUND);
        }
    }

    private String normalizeSessionType(String sessionType) {
        String normalized = StringUtils.hasText(sessionType) ? sessionType.trim().toUpperCase(Locale.ROOT) : "FACE";
        if (!List.of("FACE", "MANUAL", "MIXED").contains(normalized)) {
            throw new AppException("ATT-006", "Invalid attendance session type", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private String normalizeFinalStatus(String finalStatus) {
        String normalized = finalStatus == null ? "" : finalStatus.trim().toUpperCase(Locale.ROOT);
        if ("LATE".equals(normalized)) {
            normalized = "ABSENT";
        }
        if (!VALID_FINAL_STATUSES.contains(normalized) || "PENDING".equals(normalized)) {
            throw new AppException("ATT-007", "Invalid final attendance status", HttpStatus.BAD_REQUEST);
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
            throw new AppException("ATT-008", "Unable to serialize attendance payload", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private String attendanceRecordStudentColumn() {
        return hasColumn("public", "attendance_records", "roster_student_id")
                ? "roster_student_id"
                : "student_id";
    }

    private String rosterGroupColumn() {
        if (hasColumn("public", "booking_roster_students", "operation_group_id")) {
            return "operation_group_id";
        }
        if (hasColumn("public", "booking_roster_students", "class_id")) {
            return "class_id";
        }
        return null;
    }

    private boolean hasAttendanceRecordCheckpointColumn() {
        return hasColumn("public", "attendance_records", "checkpoint_id");
    }

    private boolean hasAttendanceSessionNameColumn() {
        return hasColumn("public", "attendance_sessions", "session_name");
    }

    private String attendanceRecordConflictTarget(String studentColumn) {
        if (hasAttendanceRecordCheckpointColumn()) {
            return "(session_id, checkpoint_id, %s)".formatted(studentColumn);
        }
        return "(session_id, %s)".formatted(studentColumn);
    }

    private UUID resolveRecordCheckpointId(UUID sessionId, UUID requestedCheckpointId) {
        if (requestedCheckpointId != null) {
            return requestedCheckpointId;
        }
        try {
            UUID checkpointId = jdbcTemplate.queryForObject(
                    "SELECT operation_checkpoint_id FROM attendance_sessions WHERE id = ?",
                    UUID.class,
                    sessionId);
            if (checkpointId != null) {
                return checkpointId;
            }
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("ATT-001", "Attendance session not found", HttpStatus.NOT_FOUND);
        }
        throw new AppException("ATT-009", "Checkpoint is required for attendance record", HttpStatus.BAD_REQUEST);
    }

    private boolean hasColumn(String schema, String table, String column) {
        Boolean exists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM information_schema.columns
                    WHERE table_schema = ?
                      AND table_name = ?
                      AND column_name = ?
                )
                """,
                Boolean.class,
                schema,
                table,
                column);
        return Boolean.TRUE.equals(exists);
    }

    private void ensureCanViewAttendanceHistory(UUID actorId, UUID tourId) {
        if (hasStaffAttendanceOverride()) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM operation_plans WHERE id = ? AND status <> 'CANCELLED'",
                    Integer.class,
                    tourId);
            if (count == null || count == 0) {
                throw new AppException("ATT-006", "Active tour not found", HttpStatus.NOT_FOUND);
            }
            return;
        }
        if (schoolTourAccessService.canAccessTourAsSchoolRep(actorId, tourId)) {
            return;
        }
        ensureManagedTourInPrepWindow(actorId, tourId);
    }

    private ActiveAttendanceTourResponse loadTourMeta(UUID actorId, UUID tourId) {
        List<ActiveAttendanceTourResponse> rows;
        if (hasStaffAttendanceOverride()) {
            rows = jdbcTemplate.query(
                    GUIDE_TOUR_SELECT + " WHERE op.id = ? " + GUIDE_TOUR_GROUP_BY,
                    (rs, rowNum) -> mapGuideTourRow(rs),
                    tourId);
        } else if (schoolTourAccessService.isSchoolRepresentative(actorId)) {
            rows = jdbcTemplate.query(
                    GUIDE_TOUR_SELECT + " WHERE op.id = ? " + SCHOOL_ASSIGNMENT_FILTER + GUIDE_TOUR_GROUP_BY,
                    (rs, rowNum) -> mapGuideTourRow(rs),
                    tourId,
                    actorId);
        } else {
            rows = jdbcTemplate.query(
                    GUIDE_TOUR_SELECT + " WHERE op.id = ? " + GUIDE_ASSIGNMENT_FILTER + GUIDE_TOUR_GROUP_BY,
                    (rs, rowNum) -> mapGuideTourRow(rs),
                    tourId,
                    actorId,
                    actorId,
                    actorId,
                    actorId);
        }
        if (rows.isEmpty()) {
            throw new AppException("ATT-006", "Active tour not found", HttpStatus.NOT_FOUND);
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

    private List<HistoryActivityRow> loadHistoryActivities(UUID tourId) {
        String planItemExists = hasAttendanceSessionPlanItemColumn()
                ? """
                  OR EXISTS (
                      SELECT 1 FROM attendance_sessions s
                      WHERE s.operation_plan_item_id = i.id
                  )
                  """
                : "";
        return jdbcTemplate.query("""
                SELECT
                    i.id AS plan_item_id,
                    i.item_kind,
                    i.anchor_checkpoint_id AS checkpoint_id,
                    oc.name AS checkpoint_name,
                    oc.kind AS checkpoint_kind,
                    i.operation_vehicle_id,
                    CASE
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                             AND NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label) || ' · ' || TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                            THEN TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label)
                        ELSE COALESCE(NULLIF(TRIM(ov.vehicle_type), ''), 'Xe')
                    END AS vehicle_label,
                    i.title,
                    i.planned_start,
                    i.planned_end,
                    i.sort_order,
                    COALESCE(act.name, act_anchor.name) AS activity_name,
                    COALESCE(dest.destination_name, dest_anchor.destination_name) AS destination_name,
                    NULLIF(TRIM(i.attendance_config->>'legType'), '') AS leg_type
                FROM operation_plan_items i
                LEFT JOIN operation_checkpoints oc ON oc.id = i.anchor_checkpoint_id
                LEFT JOIN operation_vehicles ov ON ov.id = i.operation_vehicle_id
                LEFT JOIN activity_templates act ON act.id = i.activity_id
                LEFT JOIN destinations dest ON dest.id = act.destination_id
                LEFT JOIN activity_templates act_anchor ON act_anchor.id = oc.activity_id
                LEFT JOIN destinations dest_anchor ON dest_anchor.id = act_anchor.destination_id
                WHERE i.operation_plan_id = ?
                  AND (
                      i.item_kind = 'ATTENDANCE'
                      %s
                  )
                ORDER BY i.planned_start ASC NULLS LAST, i.sort_order ASC, i.title ASC
                """.formatted(planItemExists),
                (rs, rowNum) -> new HistoryActivityRow(
                        rs.getObject("plan_item_id", UUID.class),
                        rs.getObject("checkpoint_id", UUID.class),
                        rs.getString("title"),
                        rs.getString("activity_name"),
                        rs.getString("destination_name"),
                        rs.getString("checkpoint_name"),
                        rs.getString("checkpoint_kind"),
                        rs.getString("item_kind"),
                        rs.getString("leg_type"),
                        toInstant(rs.getTimestamp("planned_start")),
                        toInstant(rs.getTimestamp("planned_end")),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label")),
                tourId);
    }

    private List<HistorySessionRow> loadHistorySessions(UUID tourId) {
        String sessionNameSelect = hasAttendanceSessionNameColumn() ? "s.session_name" : "NULL::text";
        String planItemSelect = hasAttendanceSessionPlanItemColumn()
                ? "s.operation_plan_item_id"
                : "NULL::uuid";
        String vehicleSelect = hasAttendanceSessionVehicleColumn()
                ? "s.operation_vehicle_id"
                : "NULL::uuid";
        return jdbcTemplate.query("""
                SELECT
                    s.id AS session_id,
                    s.operation_checkpoint_id AS checkpoint_id,
                    %s AS plan_item_id,
                    %s AS operation_vehicle_id,
                    %s AS session_name,
                    s.session_type,
                    s.status,
                    s.started_at,
                    s.closed_at,
                    starter.full_name AS started_by_name
                FROM attendance_sessions s
                LEFT JOIN accounts starter ON starter.id = s.started_by
                WHERE s.tour_id = ?
                ORDER BY s.started_at DESC
                """.formatted(planItemSelect, vehicleSelect, sessionNameSelect),
                (rs, rowNum) -> new HistorySessionRow(
                        rs.getObject("session_id", UUID.class),
                        rs.getObject("checkpoint_id", UUID.class),
                        rs.getObject("plan_item_id", UUID.class),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("session_name"),
                        rs.getString("session_type"),
                        rs.getString("status"),
                        toInstant(rs.getTimestamp("started_at")),
                        toInstant(rs.getTimestamp("closed_at")),
                        rs.getString("started_by_name")),
                tourId);
    }

    private List<HistoryStudentRow> loadHistoryRoster(UUID tourId) {
        String groupColumn = rosterGroupColumn();
        String groupSelect = groupColumn == null
                ? "NULL::uuid AS class_id"
                : "brs.%s AS class_id".formatted(groupColumn);
        return jdbcTemplate.query("""
                SELECT DISTINCT
                    brs.id AS roster_student_id,
                    brs.student_code_hash AS student_code,
                    brs.full_name_encrypted,
                    brs.full_name_masked,
                    brs.row_number,
                    brs.gender,
                    %s,
                    brs.class_name,
                    ovr.operation_vehicle_id,
                    CASE
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                             AND NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label) || ' · ' || TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                            THEN TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label)
                        ELSE COALESCE(NULLIF(TRIM(ov.vehicle_type), ''), 'Xe')
                    END AS vehicle_label
                FROM booking_roster_students brs
                LEFT JOIN operation_vehicle_rosters ovr
                    ON ovr.roster_student_id = brs.id
                   AND ovr.active = true
                LEFT JOIN operation_vehicles ov ON ov.id = ovr.operation_vehicle_id
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY brs.class_name, brs.row_number
                """.formatted(groupSelect),
                (rs, rowNum) -> new HistoryStudentRow(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("student_code"),
                        rosterStudentNameResolver.resolve(
                                rs.getString("full_name_encrypted"),
                                rs.getString("full_name_masked"),
                                (Integer) rs.getObject("row_number")),
                        rs.getString("class_name"),
                        rs.getString("gender"),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label")),
                tourId);
    }

    private List<HistoryRecordRow> loadHistoryRecords(UUID tourId) {
        String studentColumn = attendanceRecordStudentColumn();
        String sessionNameSelect = hasAttendanceSessionNameColumn() ? "s.session_name" : "NULL::text";
        return jdbcTemplate.query("""
                SELECT
                    r.session_id,
                    r.%1$s AS roster_student_id,
                    r.final_status,
                    r.method,
                    r.confidence,
                    COALESCE(r.recorded_at, r.updated_at, r.created_at) AS recorded_at,
                    r.overridden_at,
                    r.override_reason,
                    COALESCE(r.overridden_by, s.started_by) AS marked_by_account_id,
                    COALESCE(marker.full_name, starter.full_name) AS marked_by_name,
                    %2$s AS session_name
                FROM attendance_records r
                JOIN attendance_sessions s ON s.id = r.session_id
                LEFT JOIN accounts marker ON marker.id = r.overridden_by
                LEFT JOIN accounts starter ON starter.id = s.started_by
                WHERE s.tour_id = ?
                """.formatted(studentColumn, sessionNameSelect),
                (rs, rowNum) -> new HistoryRecordRow(
                        rs.getObject("session_id", UUID.class),
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("final_status"),
                        rs.getString("method"),
                        rs.getBigDecimal("confidence"),
                        toInstant(rs.getTimestamp("recorded_at")),
                        toInstant(rs.getTimestamp("overridden_at")),
                        rs.getString("override_reason"),
                        rs.getObject("marked_by_account_id", UUID.class),
                        rs.getString("marked_by_name"),
                        rs.getString("session_name")),
                tourId);
    }

    private TourAttendanceHistoryResponse.StudentHistory toStudentHistory(
            HistoryStudentRow student,
            HistoryRecordRow record) {
        String status = record == null || !StringUtils.hasText(record.status()) ? "PENDING" : record.status();
        boolean pending = "PENDING".equalsIgnoreCase(status);
        return new TourAttendanceHistoryResponse.StudentHistory(
                student.rosterStudentId(),
                student.studentCode(),
                student.fullName(),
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

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private boolean hasAttendanceSessionPlanItemColumn() {
        return hasColumn("public", "attendance_sessions", "operation_plan_item_id");
    }

    private record HistoryActivityRow(
            UUID planItemId,
            UUID checkpointId,
            String title,
            String activityName,
            String destinationName,
            String checkpointName,
            String checkpointKind,
            String itemKind,
            String legType,
            Instant plannedStart,
            Instant plannedEnd,
            UUID operationVehicleId,
            String vehicleLabel) {
    }

    private record HistorySessionRow(
            UUID sessionId,
            UUID checkpointId,
            UUID planItemId,
            UUID operationVehicleId,
            String sessionName,
            String sessionType,
            String status,
            Instant startedAt,
            Instant closedAt,
            String startedByName) {
    }

    private record HistoryStudentRow(
            UUID rosterStudentId,
            String studentCode,
            String fullName,
            String className,
            String gender,
            UUID operationVehicleId,
            String vehicleLabel) {
    }

    private record HistoryRecordRow(
            UUID sessionId,
            UUID rosterStudentId,
            String status,
            String method,
            BigDecimal confidence,
            Instant recordedAt,
            Instant overriddenAt,
            String overrideReason,
            UUID markedByAccountId,
            String markedByName,
            String sessionName) {
    }

    private record StudentRosterItem(UUID rosterStudentId, UUID schoolId) {
    }

    private record PlannedAttendanceItem(
            UUID planItemId,
            UUID operationPlanId,
            UUID checkpointId,
            Instant plannedStart,
            Instant plannedEnd) {
    }

    private record AttendanceRecordSnapshot(
            UUID sessionId,
            UUID checkpointId,
            UUID rosterStudentId,
            String finalStatus,
            String method,
            String overrideReason,
            Instant updatedAt) {
        private Long serverVersion() {
            return updatedAt == null ? null : updatedAt.toEpochMilli();
        }

        private Map<String, Object> toServerValue() {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("attendanceSessionId", sessionId);
            value.put("checkpointId", checkpointId);
            value.put("rosterStudentId", rosterStudentId);
            value.put("finalStatus", finalStatus);
            value.put("method", method);
            value.put("overrideReason", overrideReason);
            value.put("updatedAt", updatedAt);
            return value;
        }
    }

    private record OfflineCheckpointCompletePayload(
            UUID tourId,
            UUID operationVehicleId,
            UUID checkpointId) {
    }
}
