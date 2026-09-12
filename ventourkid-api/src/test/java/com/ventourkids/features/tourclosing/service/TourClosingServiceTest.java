package com.ventourkids.features.tourclosing.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.dto.AttendanceSessionResultsResponse;
import com.ventourkids.features.attendance.service.AttendanceSessionService;
import com.ventourkids.features.attendance.service.ActualHeadcountService;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.incident.service.IncidentDisplayContextService;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.tourclosing.dto.ClosingReadyCheckResponse;
import com.ventourkids.features.tourclosing.dto.CompleteTourRequest;
import com.ventourkids.features.tourclosing.dto.CompleteTourResponse;
import com.ventourkids.features.tourclosing.dto.ConfirmFinalAttendanceRequest;
import com.ventourkids.features.tourclosing.dto.SubmitFeedbackRequest;
import com.ventourkids.features.tourclosing.dto.TourClosingChecklistResponse;
import com.ventourkids.features.tourclosing.entity.ClosingGates;
import com.ventourkids.features.tourclosing.entity.TourClosingChecklist;
import com.ventourkids.features.tourclosing.entity.TourClosingStatus;
import com.ventourkids.features.tourclosing.repository.TourClosingChecklistRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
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
import com.ventourkids.features.tourclosing.repository.TourClosingJdbcRepository;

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
import static org.mockito.ArgumentMatchers.nullable;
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
    private IncidentReportRepository incidentReportRepository;
    @Mock
    private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock
    private OperationPlanService operationPlanService;
    @Mock
    private ActualHeadcountService actualHeadcountService;
    @Mock
    private ClosingReportExportService closingReportExportService;
    @Mock
    private TourClosingJdbcRepository tourClosingJdbcRepository;
    @Mock
    private IncidentDisplayContextService incidentDisplayContextService;
    @Mock
    private com.ventourkids.features.attendance.service.VehicleInspectionService vehicleInspectionService;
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
                incidentReportRepository,
                tourGuideProfileRepository,
                operationPlanService,
                actualHeadcountService,
                closingReportExportService,
                tourClosingJdbcRepository,
                incidentDisplayContextService,
                vehicleInspectionService,
                tourClosingSelf);

        planId = UUID.randomUUID();
        actorId = UUID.randomUUID();
        plan = new OperationPlan();
        plan.setId(planId);
        plan.setStatus(OperationPlanStatus.IN_PROGRESS);

        lenient().when(tourClosingSelf.getObject()).thenAnswer(inv -> service);
        lenient().when(actualHeadcountService.listSubmittedForPlan(any())).thenReturn(List.of());
        lenient().when(vehicleInspectionService.listFailureHistoryForReport(any())).thenReturn(List.of());
        lenient().when(incidentDisplayContextService.resolveAffectedStudents(any(), any()))
                .thenReturn(List.of());
        lenient().when(incidentDisplayContextService.resolveReporterName(nullable(UUID.class)))
                .thenAnswer(inv -> {
                    UUID id = inv.getArgument(0);
                    return id == null ? "Không rõ" : "Reporter " + id;
                });
    }

    @Test
    void getOrCreate_lazyCreatesChecklistWithHandoverVehicles() {
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.empty());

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
        when(tourClosingJdbcRepository.findSessionTourIds(sessionId))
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
        when(tourClosingJdbcRepository.findSessionTourIds(sessionId))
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
    void syncHandoverAfterDropoff_confirmsVehicleAndMarksFinalAttendanceWhenAllDone() {
        UUID vehicleId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        TourClosingChecklist existing = baseChecklist();
        ClosingGates.HandoverVehicleEntry entry = new ClosingGates.HandoverVehicleEntry();
        entry.setOperationVehicleId(vehicleId);
        entry.setLabel("Xe 01");
        existing.getGates().getHandover().getByVehicle().add(entry);

        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checklistRepository.findByOperationPlanId(planId)).thenReturn(Optional.of(existing));
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of());
        when(tourClosingJdbcRepository.findDropoffAttendanceSessions(planId)).thenReturn(List.of());
        when(tourClosingJdbcRepository.countActiveRosterStudents(planId)).thenReturn(0);
        when(tourClosingJdbcRepository.hasAttendanceSessionVehicleColumn()).thenReturn(false);
        when(tourClosingJdbcRepository.findClosedDropoffSessionsBasic(planId)).thenReturn(List.of());
        when(checklistRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.syncHandoverAfterDropoff(planId, vehicleId, actorId, checkpointId);

        assertThat(existing.getGates().getHandover().isOk()).isTrue();
        assertThat(existing.getGates().getHandover().getByVehicle().get(0).isConfirmed()).isTrue();
        assertThat(existing.getGates().getHandover().getByVehicle().get(0).getConfirmedSource())
                .isEqualTo("DROPOFF");
        assertThat(existing.getGates().getFinalAttendance().isOk()).isTrue();
        assertThat(existing.getGates().getFinalAttendance().getSessionId()).isNull();
        // With handover + final attendance OK and no open incidents, auto-complete can finish.
        assertThat(existing.getStatus()).isIn(TourClosingStatus.IN_PROGRESS, TourClosingStatus.COMPLETED,
                TourClosingStatus.READY_TO_COMPLETE);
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
        when(tourClosingJdbcRepository.findSessionTourIds(sessionId))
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
        when(tourClosingJdbcRepository.findOpenAttendanceSessions(planId))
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
        when(tourClosingJdbcRepository.findOpenAttendanceSessions(planId)).thenReturn(List.of());
        when(incidentReportRepository.findByTourInstanceIdOrderByCreatedAtDesc(planId)).thenReturn(List.of());
        when(tourClosingJdbcRepository.countAttendanceSessions(planId)).thenReturn(1);
        Map<String, Object> reportBase = new java.util.LinkedHashMap<>();
        reportBase.put("planned_date", "2026-08-01");
        reportBase.put("school_name", "School");
        reportBase.put("package_name", "Tour");
        when(tourClosingJdbcRepository.findTourReportBaseInfo(planId)).thenReturn(List.of(reportBase));
        when(tourClosingJdbcRepository.findCheckpointsForReport(planId)).thenReturn(List.of());
        when(tourClosingJdbcRepository.findDropoffAttendanceSessions(planId)).thenReturn(List.of());
        when(tourClosingJdbcRepository.countActiveRosterStudents(planId)).thenReturn(0);
        when(tourClosingJdbcRepository.hasAttendanceSessionVehicleColumn()).thenReturn(false);
        when(tourClosingJdbcRepository.findClosedDropoffSessionsBasic(planId)).thenReturn(List.of());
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
