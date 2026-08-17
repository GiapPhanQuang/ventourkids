package com.ventourkids.features.tourclosing.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.dto.AttendanceSessionResultsResponse;
import com.ventourkids.features.attendance.service.AttendanceSessionService;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.tourclosing.dto.ClosingReadyCheckResponse;
import com.ventourkids.features.tourclosing.dto.CompleteTourRequest;
import com.ventourkids.features.tourclosing.dto.CompleteTourResponse;
import com.ventourkids.features.tourclosing.dto.ConfirmFinalAttendanceRequest;
import com.ventourkids.features.tourclosing.dto.ConfirmHandoverRequest;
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
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TourClosingServiceTest {

    @Mock
    private TourClosingChecklistRepository checklistRepository;
    @Mock
    private OperationPlanRepository operationPlanRepository;
    @Mock
    private OperationVehicleRepository operationVehicleRepository;
    @Mock
    private OperationVehicleRosterRepository operationVehicleRosters;
    @Mock
    private AttendanceSessionService attendanceSessionService;
    @Mock
    private TrackerAssignmentRepository trackerAssignmentRepository;
    @Mock
    private TrackerAssignmentService trackerAssignmentService;
    @Mock
    private GpsDeviceRepository gpsDeviceRepository;
    @Mock
    private DeviceQrCodeService deviceQrCodeService;
    @Mock
    private IncidentReportRepository incidentReportRepository;
    @Mock
    private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock
    private OperationPlanService operationPlanService;
    @Mock
    private ClosingReportExportService closingReportExportService;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private ObjectProvider<TourClosingService> tourClosingSelf;

    private TourClosingService service;

    private UUID planId;
    private UUID actorId;
    private OperationPlan plan;

    @BeforeEach
    void setUp() {
        service = new TourClosingService(
                checklistRepository,
                operationPlanRepository,
                operationVehicleRepository,
                operationVehicleRosters,
                attendanceSessionService,
                trackerAssignmentRepository,
                trackerAssignmentService,
                gpsDeviceRepository,
                deviceQrCodeService,
                incidentReportRepository,
                tourGuideProfileRepository,
                operationPlanService,
                closingReportExportService,
                jdbcTemplate,
                tourClosingSelf);

        planId = UUID.randomUUID();
        actorId = UUID.randomUUID();
        plan = new OperationPlan();
        plan.setId(planId);
        plan.setStatus(OperationPlanStatus.IN_PROGRESS);

        lenient().when(tourClosingSelf.getObject()).thenAnswer(inv -> service);
    }

    @Test
    void getOrCreate_lazyCreatesChecklistWithHandoverVehicles() {
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.empty());
        when(trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(planId)).thenReturn(List.of());

        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setOperationPlanId(planId);
        vehicle.setVehicleType("BUS");
        vehicle.setExternalLabel("Xe 01");
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of(vehicle));

        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.getOrCreate(planId);

        assertThat(response.operationPlanId()).isEqualTo(planId);
        assertThat(response.status()).isEqualTo(TourClosingStatus.IN_PROGRESS);
        assertThat(response.gates().getHandover().getByVehicle()).hasSize(1);
        assertThat(response.gates().getHandover().getByVehicle().get(0).getLabel()).isEqualTo("Xe 01");
        assertThat(response.gates().getReport().isOk()).isFalse();
    }

    @Test
    void getOrCreate_rejectsPlanNotInProgress() {
        plan.setStatus(OperationPlanStatus.READY);
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));

        AppException ex = assertThrows(AppException.class, () -> service.getOrCreate(planId));
        assertThat(ex.getCode()).isEqualTo("CLS-007");
    }

    @Test
    void getOrCreate_rejectsExistingChecklistWhenPlanNotInProgress() {
        // Checklist cũ còn sót lại từ lúc kế hoạch từng chạy: không được mở lại khi kế hoạch
        // đã quay về PLANNING, nếu không UI hiện "IN_PROGRESS" cho tour chưa khởi hành.
        plan.setStatus(OperationPlanStatus.PLANNING);
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));

        AppException ex = assertThrows(AppException.class, () -> service.getOrCreate(planId));
        assertThat(ex.getCode()).isEqualTo("CLS-007");
        verify(checklistRepository, never()).findByOperationPlanId(planId);
    }

    @Test
    void confirmFinalAttendance_setsOkWhenSessionClosedAndMatched() {
        TourClosingChecklist existing = baseChecklist();
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));

        UUID sessionId = UUID.randomUUID();
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(sessionId)))
                .thenReturn(List.of(planId));
        when(attendanceSessionService.getResults(sessionId)).thenReturn(
                new AttendanceSessionResultsResponse(
                        sessionId,
                        "CLOSED",
                        Map.of("total", 10, "present", 9, "absent", 1, "late", 0, "pending", 0),
                        List.of()));
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.confirmFinalAttendance(
                planId, actorId, new ConfirmFinalAttendanceRequest(sessionId));

        assertThat(response.gates().getFinalAttendance().isOk()).isTrue();
    }

    @Test
    void confirmFinalAttendance_notOkWhenPending() {
        TourClosingChecklist existing = baseChecklist();
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));

        UUID sessionId = UUID.randomUUID();
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(sessionId)))
                .thenReturn(List.of(planId));
        when(attendanceSessionService.getResults(sessionId)).thenReturn(
                new AttendanceSessionResultsResponse(
                        sessionId,
                        "CLOSED",
                        Map.of("total", 10, "present", 8, "absent", 0, "late", 0, "pending", 2),
                        List.of()));
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.confirmFinalAttendance(
                planId, actorId, new ConfirmFinalAttendanceRequest(sessionId));

        assertThat(response.gates().getFinalAttendance().isOk()).isFalse();
        assertThat(response.status()).isEqualTo(TourClosingStatus.IN_PROGRESS);
    }

    @Test
    void confirmHandover_marksVehicleAndRecomputesOk() {
        UUID vehicleId = UUID.randomUUID();
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setOperationPlanId(planId);
        TourClosingChecklist existing = baseChecklist();
        ClosingGates.HandoverVehicleEntry entry = new ClosingGates.HandoverVehicleEntry();
        entry.setOperationVehicleId(vehicleId);
        entry.setLabel("Xe 01");
        existing.getGates().getHandover().getByVehicle().add(entry);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of(vehicle));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class),
                eq(planId), eq(vehicleId), eq(vehicleId))).thenReturn(List.of());
        when(jdbcTemplate.queryForObject(anyString(), eq(Boolean.class), eq(planId), eq(vehicleId)))
                .thenReturn(true);
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.confirmHandover(
                planId, actorId, new ConfirmHandoverRequest(vehicleId));

        assertThat(response.gates().getHandover().isOk()).isTrue();
        assertThat(response.gates().getHandover().getByVehicle().get(0).isConfirmed()).isTrue();
        assertThat(response.gates().getHandover().getByVehicle().get(0).getConfirmedSource())
                .isEqualTo("MANUAL");
    }

    @Test
    void confirmHandover_rejectsVehicleWithoutCompletedDropoff() {
        UUID vehicleId = UUID.randomUUID();
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setOperationPlanId(planId);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(baseChecklist()));
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of(vehicle));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class),
                eq(planId), eq(vehicleId), eq(vehicleId))).thenReturn(List.of());
        when(jdbcTemplate.queryForObject(anyString(), eq(Boolean.class), eq(planId), eq(vehicleId)))
                .thenReturn(false);

        AppException ex = assertThrows(AppException.class, () -> service.confirmHandover(
                planId, actorId, new ConfirmHandoverRequest(vehicleId)));

        assertThat(ex.getCode()).isEqualTo("CLS_VEHICLE_DROPOFF_INCOMPLETE");
    }

    @Test
    void confirmHandover_rejectsGuideAssignedToAnotherVehicle() {
        UUID vehicleId = UUID.randomUUID();
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setOperationPlanId(planId);
        vehicle.setTourGuideProfileId(UUID.randomUUID());
        TourGuideProfile actorGuide = new TourGuideProfile();
        actorGuide.setId(UUID.randomUUID());

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(baseChecklist()));
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of(vehicle));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class),
                eq(planId), eq(vehicleId), eq(vehicleId))).thenReturn(List.of());
        when(jdbcTemplate.queryForObject(anyString(), eq(Boolean.class), eq(planId), eq(vehicleId)))
                .thenReturn(true);
        when(tourGuideProfileRepository.findByAccount_Id(actorId)).thenReturn(Optional.of(actorGuide));

        AppException ex = assertThrows(AppException.class, () -> service.confirmHandover(
                planId, actorId, false, new ConfirmHandoverRequest(vehicleId)));

        assertThat(ex.getCode()).isEqualTo("CLS_VEHICLE_ACTION_FORBIDDEN");
    }

    @Test
    void syncHandoverAfterDropoff_confirmsVehicleAndMarksFinalAttendanceWhenAllDone() {
        UUID vehicleId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        TourClosingChecklist existing = baseChecklist();
        ClosingGates.HandoverVehicleEntry entry = new ClosingGates.HandoverVehicleEntry();
        entry.setOperationVehicleId(vehicleId);
        entry.setLabel("Xe 01");
        existing.getGates().getHandover().getByVehicle().add(entry);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of());
        when(jdbcTemplate.query(anyString(), any(RowMapper.class),
                eq(planId), eq(checkpointId), eq(vehicleId), eq(vehicleId)))
                .thenReturn(List.of(sessionId));
        when(attendanceSessionService.getResults(sessionId)).thenReturn(
                new AttendanceSessionResultsResponse(
                        sessionId,
                        "CLOSED",
                        Map.of("total", 5, "present", 5, "absent", 0, "late", 0, "pending", 0),
                        List.of()));
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.syncHandoverAfterDropoff(planId, vehicleId, actorId, checkpointId);

        assertThat(existing.getGates().getHandover().isOk()).isTrue();
        assertThat(existing.getGates().getHandover().getByVehicle().get(0).isConfirmed()).isTrue();
        assertThat(existing.getGates().getHandover().getByVehicle().get(0).getConfirmedSource())
                .isEqualTo("DROPOFF");
        assertThat(existing.getGates().getFinalAttendance().isOk()).isTrue();
        assertThat(existing.getGates().getFinalAttendance().getSessionId()).isNull();
        assertThat(existing.getStatus()).isEqualTo(TourClosingStatus.IN_PROGRESS);
    }

    @Test
    void returnDevices_unassignsMatchingAssignments() {
        UUID vehicleId = UUID.randomUUID();
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setOperationPlanId(planId);
        TourClosingChecklist existing = baseChecklist();
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));

        UUID assignmentId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        TrackerAssignment assignment = TrackerAssignment.builder()
                .id(assignmentId)
                .deviceId(deviceId)
                .operationPlanId(planId)
                .operationVehicleId(vehicleId)
                .targetType("VEHICLE")
                .active(true)
                .assignedAt(Instant.now())
                .build();
        when(trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(planId))
                .thenReturn(List.of(assignment));

        GpsDevice device = new GpsDevice();
        device.setId(deviceId);
        device.setDeviceCode("GPS-01");
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.of(device));
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of(vehicle));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class),
                eq(planId), eq(vehicleId), eq(vehicleId))).thenReturn(List.of());
        when(jdbcTemplate.queryForObject(anyString(), eq(Boolean.class), eq(planId), eq(vehicleId)))
                .thenReturn(true);
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.returnDevices(
                planId, actorId, new ReturnDevicesRequest(List.of(assignmentId), null, null));

        verify(trackerAssignmentService).unassignTracker(assignmentId);
        assertThat(response.gates().getDevices().getReturnedCodes()).contains("GPS-01");
        assertThat(response.gates().getDevices().isOk()).isTrue();
        assertThat(response.gates().getDevices().getByDevice()).anyMatch(
                e -> "GPS-01".equals(e.getDeviceCode()) && e.isReturned());
    }

    @Test
    void returnDevices_fromQrPayload_marksDeviceReturned() {
        UUID vehicleId = UUID.randomUUID();
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setOperationPlanId(planId);
        TourClosingChecklist existing = baseChecklist();
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));

        UUID assignmentId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        TrackerAssignment assignment = TrackerAssignment.builder()
                .id(assignmentId)
                .deviceId(deviceId)
                .operationPlanId(planId)
                .operationVehicleId(vehicleId)
                .targetType("VEHICLE")
                .active(true)
                .assignedAt(Instant.now())
                .build();
        when(trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(planId))
                .thenReturn(List.of(assignment));

        GpsDevice device = new GpsDevice();
        device.setId(deviceId);
        device.setDeviceCode("GPS-QR-01");
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.of(device));
        when(deviceQrCodeService.resolveFromScan("GPS-QR-01:cred"))
                .thenReturn(Optional.of(device));
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of(vehicle));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class),
                eq(planId), eq(vehicleId), eq(vehicleId))).thenReturn(List.of());
        when(jdbcTemplate.queryForObject(anyString(), eq(Boolean.class), eq(planId), eq(vehicleId)))
                .thenReturn(true);
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.returnDevices(
                planId, actorId, new ReturnDevicesRequest(null, null, "GPS-QR-01:cred"));

        verify(trackerAssignmentService).unassignTracker(assignmentId);
        assertThat(response.gates().getDevices().isOk()).isTrue();
        assertThat(response.gates().getDevices().getByDevice().get(0).getReturnedSource()).isEqualTo("QR");
    }

    @Test
    void returnDevices_fromQrPayload_allowsGuideToReturnPersonalStudentTrackerOnTheirVehicle() {
        UUID vehicleId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        UUID guideProfileId = UUID.randomUUID();

        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setOperationPlanId(planId);
        vehicle.setTourGuideProfileId(guideProfileId);
        TrackerAssignment assignment = TrackerAssignment.builder()
                .id(assignmentId)
                .deviceId(deviceId)
                .operationPlanId(planId)
                .rosterStudentId(studentId)
                .targetType("SELECTED_STUDENT")
                .active(true)
                .assignedAt(Instant.now())
                .build();
        GpsDevice device = new GpsDevice();
        device.setId(deviceId);
        device.setDeviceCode("GPS-STUDENT-QR");
        TourGuideProfile guide = new TourGuideProfile();
        guide.setId(guideProfileId);
        OperationVehicleRoster roster = new OperationVehicleRoster(
                planId, vehicleId, studentId, actorId);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(baseChecklist()));
        when(trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(planId))
                .thenReturn(List.of(assignment));
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.of(device));
        when(deviceQrCodeService.resolveFromScan("GPS-STUDENT-QR:cred"))
                .thenReturn(Optional.of(device));
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of(vehicle));
        when(operationVehicleRosters.findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(planId, studentId))
                .thenReturn(Optional.of(roster));
        when(tourGuideProfileRepository.findByAccount_Id(actorId)).thenReturn(Optional.of(guide));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class),
                eq(planId), eq(vehicleId), eq(vehicleId))).thenReturn(List.of());
        when(jdbcTemplate.queryForObject(anyString(), eq(Boolean.class), eq(planId), eq(vehicleId)))
                .thenReturn(true);
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.returnDevices(
                planId, actorId, false, new ReturnDevicesRequest(null, null, "GPS-STUDENT-QR:cred"));

        verify(trackerAssignmentService).unassignTracker(assignmentId);
        assertThat(response.gates().getDevices().isOk()).isTrue();
        assertThat(response.gates().getDevices().getByDevice()).anyMatch(entry ->
                assignmentId.equals(entry.getAssignmentId())
                        && vehicleId.equals(entry.getOperationVehicleId())
                        && entry.isReturned()
                        && "QR".equals(entry.getReturnedSource()));
    }

    @Test
    void returnDevices_rejectsVehicleWithoutCompletedDropoff() {
        UUID vehicleId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setOperationPlanId(planId);
        TrackerAssignment assignment = TrackerAssignment.builder()
                .id(assignmentId)
                .deviceId(UUID.randomUUID())
                .operationPlanId(planId)
                .operationVehicleId(vehicleId)
                .targetType("VEHICLE")
                .active(true)
                .assignedAt(Instant.now())
                .build();

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(baseChecklist()));
        when(trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(planId)).thenReturn(List.of(assignment));
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of(vehicle));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class),
                eq(planId), eq(vehicleId), eq(vehicleId))).thenReturn(List.of());
        when(jdbcTemplate.queryForObject(anyString(), eq(Boolean.class), eq(planId), eq(vehicleId)))
                .thenReturn(false);

        AppException ex = assertThrows(AppException.class, () -> service.returnDevices(
                planId, actorId, new ReturnDevicesRequest(List.of(assignmentId), null, null)));

        assertThat(ex.getCode()).isEqualTo("CLS_VEHICLE_DROPOFF_INCOMPLETE");
        verify(trackerAssignmentService, never()).unassignTracker(assignmentId);
    }

    @Test
    void returnDevices_rejectsQrNotOnTour() {
        TourClosingChecklist existing = baseChecklist();
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(planId)).thenReturn(List.of());
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of());

        GpsDevice foreign = new GpsDevice();
        foreign.setId(UUID.randomUUID());
        foreign.setDeviceCode("OTHER");
        when(deviceQrCodeService.resolveFromScan("OTHER")).thenReturn(Optional.of(foreign));

        AppException ex = assertThrows(AppException.class, () -> service.returnDevices(
                planId, actorId, new ReturnDevicesRequest(null, null, "OTHER")));
        assertThat(ex.getCode()).isEqualTo("CLS-016");
    }

    @Test
    void inspectDevices_okWhenNoActiveAndCodesReturned() {
        TourClosingChecklist existing = baseChecklist();
        existing.getGates().getDevices().setExpectedCodes(List.of("GPS-01"));
        existing.getGates().getDevices().setReturnedCodes(List.of("GPS-01"));

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(planId)).thenReturn(List.of());
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of());
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.inspectDevices(planId, actorId);

        assertThat(response.gates().getDevices().isOk()).isTrue();
    }

    @Test
    void refreshIncidents_okWhenNoBlockingStatuses() {
        TourClosingChecklist existing = baseChecklist();
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));

        IncidentReport resolved = new IncidentReport();
        resolved.setId(UUID.randomUUID());
        resolved.setStatus(IncidentStatus.RESOLVED);
        when(incidentReportRepository.findByTourInstanceIdOrderByCreatedAtDesc(planId))
                .thenReturn(List.of(resolved));
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.refreshIncidents(planId);

        assertThat(response.gates().getIncidents().isOk()).isTrue();
        assertThat(response.gates().getIncidents().getOpenCount()).isZero();
    }

    @Test
    void readyCheck_excludesReportGateFromReady() {
        TourClosingChecklist existing = baseChecklist();
        existing.getGates().getFinalAttendance().setOk(true);
        existing.getGates().getHandover().setOk(true);
        existing.getGates().getDevices().setOk(true);
        existing.getGates().getIncidents().setOk(true);
        existing.getGates().getReport().setOk(false);
        existing.setStatus(TourClosingStatus.READY_TO_COMPLETE);

        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));

        ClosingReadyCheckResponse ready = service.readyCheck(planId);

        assertThat(ready.ready()).isTrue();
        assertThat(ready.reportGateOk()).isFalse();
        assertThat(ready.failedGates()).isEmpty();
    }

    @Test
    void confirmFinalAttendance_doesNotCallCompleteManually() {
        TourClosingChecklist existing = baseChecklist();
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        UUID sessionId = UUID.randomUUID();
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(sessionId)))
                .thenReturn(List.of(planId));
        when(attendanceSessionService.getResults(sessionId)).thenReturn(
                new AttendanceSessionResultsResponse(
                        sessionId, "CLOSED",
                        Map.of("total", 1, "present", 1, "absent", 0, "late", 0, "pending", 0),
                        List.of()));
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.confirmFinalAttendance(planId, actorId, new ConfirmFinalAttendanceRequest(sessionId));

        verify(operationPlanService, never()).completeManually(any(), any(), any(), anyBoolean(), any(), anyBoolean());
        verify(operationPlanService, never()).completeFromClosingChecklist(any(), any(), any());
        ArgumentCaptor<TourClosingChecklist> captor = ArgumentCaptor.forClass(TourClosingChecklist.class);
        verify(checklistRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isNotEqualTo(TourClosingStatus.COMPLETED);
    }

    @Test
    void completeTour_rejectsWhenHardGatesFail() {
        TourClosingChecklist existing = baseChecklist();
        existing.getGates().getFinalAttendance().setOk(false);
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(incidentReportRepository.findByTourInstanceIdOrderByCreatedAtDesc(planId)).thenReturn(List.of());
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AppException ex = assertThrows(AppException.class, () -> service.completeTour(
                planId, actorId, null, true, new CompleteTourRequest("done")));

        assertThat(ex.getCode()).isEqualTo("CLS-009");
        verify(operationPlanService, never()).completeManually(any(), any(), any(), anyBoolean(), any(), anyBoolean());
    }

    @Test
    void completeTour_callsCompleteManuallyAndLocksChecklist() {
        TourClosingChecklist existing = baseChecklist();
        existing.getGates().getFinalAttendance().setOk(true);
        existing.getGates().getHandover().setOk(true);
        existing.getGates().getDevices().setOk(true);
        existing.getGates().getIncidents().setOk(true);
        existing.getGates().getReport().setOk(false);
        existing.setStatus(TourClosingStatus.READY_TO_COMPLETE);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(incidentReportRepository.findByTourInstanceIdOrderByCreatedAtDesc(planId)).thenReturn(List.of());
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        when(operationPlanService.completeFromClosingChecklist(eq(planId), eq(actorId), anyString()))
                .thenReturn(null);

        CompleteTourResponse response = service.completeTour(
                planId, actorId, null, true, new CompleteTourRequest("closing done"));

        assertThat(response.checklist().status()).isEqualTo(TourClosingStatus.COMPLETED);
        assertThat(response.checklist().completedBy()).isEqualTo(actorId);
        assertThat(response.checklist().completedAt()).isNotNull();
        assertThat(response.plan()).isNull();
        verify(operationPlanService).completeFromClosingChecklist(eq(planId), eq(actorId), eq("closing done"));
        verify(operationPlanService, never()).completeManually(any(), any(), any(), anyBoolean(), any(), anyBoolean());
    }

    @Test
    void completeTour_rejectsWhenPlanNotInProgress() {
        plan.setStatus(OperationPlanStatus.COMPLETED);
        TourClosingChecklist existing = baseChecklist();
        existing.getGates().getFinalAttendance().setOk(true);
        existing.getGates().getHandover().setOk(true);
        existing.getGates().getDevices().setOk(true);
        existing.getGates().getIncidents().setOk(true);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));

        AppException ex = assertThrows(AppException.class, () -> service.completeTour(
                planId, actorId, null, true, null));
        assertThat(ex.getCode()).isEqualTo("CLS-010");
        verify(operationPlanService, never()).completeManually(any(), any(), any(), anyBoolean(), any(), anyBoolean());
    }

    @Test
    void generateReport_requiresCompletedPlan() {
        plan.setStatus(OperationPlanStatus.IN_PROGRESS);
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));

        AppException ex = assertThrows(AppException.class,
                () -> service.generateReport(planId, actorId));
        assertThat(ex.getCode()).isEqualTo("CLS-011");
    }

    @Test
    void generateReport_rejectsOpenAttendanceSessions() {
        plan.setStatus(OperationPlanStatus.COMPLETED);
        TourClosingChecklist existing = baseChecklist();
        existing.setStatus(TourClosingStatus.COMPLETED);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(jdbcTemplate.query(org.mockito.ArgumentMatchers.contains("status <> 'CLOSED'"),
                any(RowMapper.class), eq(planId)))
                .thenReturn(List.of(Map.of("id", UUID.randomUUID().toString(), "status", "OPEN")));

        AppException ex = assertThrows(AppException.class,
                () -> service.generateReport(planId, actorId));
        assertThat(ex.getCode()).isEqualTo("CLS-012");
    }

    @Test
    void generateReport_andApprove_setsReportGateOk() {
        plan.setStatus(OperationPlanStatus.COMPLETED);
        TourClosingChecklist existing = baseChecklist();
        existing.setStatus(TourClosingStatus.COMPLETED);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(jdbcTemplate.query(org.mockito.ArgumentMatchers.contains("status <> 'CLOSED'"),
                any(RowMapper.class), eq(planId)))
                .thenReturn(List.of());
        when(incidentReportRepository.findByTourInstanceIdOrderByCreatedAtDesc(planId)).thenReturn(List.of());
        when(jdbcTemplate.queryForObject(org.mockito.ArgumentMatchers.contains("count(*)"),
                eq(Integer.class), eq(planId)))
                .thenReturn(1);
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse generated = service.generateReport(planId, actorId);
        assertThat(generated.reportSnapshot()).isNotNull();
        assertThat(generated.reportSnapshot()).containsKey("generatedAt");
        assertThat(generated.gates().getReport().isOk()).isFalse();

        TourClosingChecklistResponse approved = service.approveReport(planId, actorId);
        assertThat(approved.gates().getReport().isOk()).isTrue();
        assertThat(approved.gates().getReport().getApprovedBy()).isEqualTo(actorId);
    }

    @Test
    void submitFeedback_appendsJsonEntry() {
        plan.setStatus(OperationPlanStatus.COMPLETED);
        TourClosingChecklist existing = baseChecklist();
        existing.setStatus(TourClosingStatus.COMPLETED);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.submitFeedback(
                planId,
                actorId,
                "PARENT",
                new SubmitFeedbackRequest(null, 5, "Good tour", "TOUR"));

        assertThat(response.feedbacks()).hasSize(1);
        assertThat(response.feedbacks().get(0).get("rating")).isEqualTo(5);
        assertThat(response.feedbacks().get(0).get("actorRole")).isEqualTo("PARENT");
        assertThat(response.status()).isEqualTo(TourClosingStatus.COMPLETED);
    }

    @Test
    void submitFeedback_sameAccountUpdatesExisting() {
        plan.setStatus(OperationPlanStatus.COMPLETED);
        TourClosingChecklist existing = baseChecklist();
        existing.setStatus(TourClosingStatus.COMPLETED);
        existing.getFeedbacks().add(Map.of(
                "id", UUID.randomUUID().toString(),
                "actorRole", "PARENT",
                "submittedByAccountId", actorId.toString(),
                "rating", 3,
                "comment", "ok",
                "targetType", "TOUR"));

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.submitFeedback(
                planId, actorId, "PARENT",
                new SubmitFeedbackRequest(null, 5, "Updated", "TOUR"));

        assertThat(response.feedbacks()).hasSize(1);
        assertThat(response.feedbacks().get(0).get("rating")).isEqualTo(5);
        assertThat(response.feedbacks().get(0).get("comment")).isEqualTo("Updated");
    }

    @Test
    void submitFeedback_allowsTeacherRole() {
        plan.setStatus(OperationPlanStatus.COMPLETED);
        TourClosingChecklist existing = baseChecklist();
        existing.setStatus(TourClosingStatus.COMPLETED);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TourClosingChecklistResponse response = service.submitFeedback(
                planId,
                actorId,
                "TEACHER",
                new SubmitFeedbackRequest(null, 4, "Class trip went well", "TOUR"));

        assertThat(response.feedbacks()).hasSize(1);
        assertThat(response.feedbacks().get(0).get("actorRole")).isEqualTo("TEACHER");
        assertThat(response.feedbacks().get(0).get("rating")).isEqualTo(4);
    }

    @Test
    void submitFeedback_rejectsInvalidRole() {
        plan.setStatus(OperationPlanStatus.COMPLETED);
        TourClosingChecklist existing = baseChecklist();
        existing.setStatus(TourClosingStatus.COMPLETED);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));

        AppException ex = assertThrows(AppException.class, () -> service.submitFeedback(
                planId, actorId, "TOUR_GUIDE",
                new SubmitFeedbackRequest("PARENT", 4, "nope", null)));
        assertThat(ex.getCode()).isEqualTo("CLS-014");
    }

    private TourClosingChecklist baseChecklist() {
        TourClosingChecklist checklist = new TourClosingChecklist();
        checklist.setId(UUID.randomUUID());
        checklist.setOperationPlanId(planId);
        checklist.setStatus(TourClosingStatus.IN_PROGRESS);
        checklist.setGates(ClosingGates.template());
        checklist.setFeedbacks(new ArrayList<>());
        checklist.setCreatedAt(Instant.now());
        checklist.setUpdatedAt(Instant.now());
        return checklist;
    }
}
