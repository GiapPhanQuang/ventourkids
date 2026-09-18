package com.ventourkids.features.attendance.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceCheckpointResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceItineraryResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceStudentResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceTourResponse;
import com.ventourkids.features.attendance.dto.AttendanceRecordResponse;
import com.ventourkids.features.attendance.dto.AttendanceSessionResultsResponse;
import com.ventourkids.features.attendance.dto.CloseAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.FieldAllergyAlertResponse;
import com.ventourkids.features.attendance.dto.OverrideAttendanceRecordRequest;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionRequest;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.TourAttendanceHistoryResponse;
import com.ventourkids.features.attendance.service.ActualHeadcountService;
import com.ventourkids.features.attendance.service.AttendanceSessionService;
import com.ventourkids.features.attendance.service.FieldAllergyAlertService;
import com.ventourkids.features.attendance.service.VehicleInspectionService;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AttendanceSessionControllerTest {
    private final AttendanceSessionService attendanceSessionService = mock(AttendanceSessionService.class);
    private final FieldAllergyAlertService fieldAllergyAlertService = mock(FieldAllergyAlertService.class);
    private final VehicleInspectionService vehicleInspectionService = mock(VehicleInspectionService.class);
    private final ActualHeadcountService actualHeadcountService = mock(ActualHeadcountService.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AttendanceSessionController controller =
            new AttendanceSessionController(
                    attendanceSessionService,
                    fieldAllergyAlertService,
                    vehicleInspectionService,
                    actualHeadcountService,
                    objectMapper);

    @Test
    void listActiveToursDelegatesAuthenticatedActor() {
        UUID actorId = UUID.randomUUID();
        ActiveAttendanceTourResponse tour = new ActiveAttendanceTourResponse(
                UUID.randomUUID(),
                "Zoo field trip",
                "IN_PROGRESS",
                LocalDate.parse("2026-08-02"),
                UUID.randomUUID(),
                "Sunrise School",
                32,
                "ONGOING",
                "IN_PROGRESS",
                null,
                null);
        when(attendanceSessionService.listActiveTours(actorId)).thenReturn(List.of(tour));

        ApiResponse<List<ActiveAttendanceTourResponse>> response = controller.listActiveTours(authentication(actorId));

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Active attendance tours retrieved");
        assertThat(response.data()).containsExactly(tour);
        verify(attendanceSessionService).listActiveTours(actorId);
    }

    @Test
    void listUpcomingToursDelegatesWithDays() {
        UUID actorId = UUID.randomUUID();
        ActiveAttendanceTourResponse tour = new ActiveAttendanceTourResponse(
                UUID.randomUUID(),
                "Museum trip",
                "CONFIRMED",
                LocalDate.parse("2026-08-20"),
                UUID.randomUUID(),
                "Sunrise School",
                20,
                "CONFIRMED",
                "READY",
                null,
                null);
        when(attendanceSessionService.listUpcomingTours(actorId, 30)).thenReturn(List.of(tour));

        ApiResponse<List<ActiveAttendanceTourResponse>> response =
                controller.listUpcomingTours(30, authentication(actorId));

        assertThat(response.message()).isEqualTo("Upcoming attendance tours retrieved");
        assertThat(response.data()).containsExactly(tour);
        verify(attendanceSessionService).listUpcomingTours(actorId, 30);
    }

    @Test
    void listTourHistoryDelegatesWithDays() {
        UUID actorId = UUID.randomUUID();
        ActiveAttendanceTourResponse tour = new ActiveAttendanceTourResponse(
                UUID.randomUUID(),
                "Past trip",
                "COMPLETED",
                LocalDate.parse("2026-07-20"),
                UUID.randomUUID(),
                "Sunrise School",
                18,
                "COMPLETED",
                "COMPLETED",
                "COMPLETED",
                Instant.parse("2026-07-20T15:00:00Z"));
        when(attendanceSessionService.listTourHistory(actorId, 30)).thenReturn(List.of(tour));

        ApiResponse<List<ActiveAttendanceTourResponse>> response =
                controller.listTourHistory(30, authentication(actorId));

        assertThat(response.message()).isEqualTo("Tour history retrieved");
        assertThat(response.data()).containsExactly(tour);
        verify(attendanceSessionService).listTourHistory(actorId, 30);
    }

    @Test
    void getTourAttendanceHistoryDelegatesAuthenticatedActor() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        TourAttendanceHistoryResponse serviceResponse = new TourAttendanceHistoryResponse(
                tourId,
                "Zoo field trip",
                "IN_PROGRESS",
                LocalDate.parse("2026-08-13"),
                UUID.randomUUID(),
                "Sunrise School",
                32,
                List.of());
        when(attendanceSessionService.getTourAttendanceHistory(actorId, tourId, null, null))
                .thenReturn(serviceResponse);

        ApiResponse<TourAttendanceHistoryResponse> response =
                controller.getTourAttendanceHistory(tourId, null, null, authentication(actorId));

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Tour attendance history retrieved");
        assertThat(response.data().tourId()).isEqualTo(tourId);
        assertThat(response.data().activities()).isEmpty();
        verify(attendanceSessionService).getTourAttendanceHistory(actorId, tourId, null, null);
    }

    @Test
    void listActiveTourStudentsPassesOptionalVehicleFilter() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        ActiveAttendanceStudentResponse student = new ActiveAttendanceStudentResponse(
                UUID.randomUUID(),
                "STU001",
                "Nguyen An",
                LocalDate.parse("2016-03-10"),
                "M",
                UUID.randomUUID(),
                "3A",
                vehicleId,
                "Xe số 01 · 30G-505.18");
        when(attendanceSessionService.listActiveTourStudents(actorId, tourId, vehicleId)).thenReturn(List.of(student));

        ApiResponse<List<ActiveAttendanceStudentResponse>> response =
                controller.listActiveTourStudents(tourId, vehicleId, authentication(actorId));

        assertThat(response.message()).isEqualTo("Active tour students retrieved");
        assertThat(response.data()).containsExactly(student);
        verify(attendanceSessionService).listActiveTourStudents(actorId, tourId, vehicleId);
    }

    @Test
    void listFoodAllergyAlertsDelegatesOnlyAuthenticatedActorAndTour() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        FieldAllergyAlertResponse alert = new FieldAllergyAlertResponse(
                UUID.randomUUID(), "Nguyen An", "3A", UUID.randomUUID(), "Xe 01",
                com.ventourkids.features.roster.entity.MedicalSeverity.CRITICAL,
                "Hải sản", null, "Có thuốc cấp cứu");
        when(fieldAllergyAlertService.listForAssignedVehicles(actorId, tourId)).thenReturn(List.of(alert));

        ApiResponse<List<FieldAllergyAlertResponse>> response =
                controller.listFoodAllergyAlerts(tourId, authentication(actorId));

        assertThat(response.message()).isEqualTo("Assigned vehicle food-allergy alerts retrieved");
        assertThat(response.data()).containsExactly(alert);
        verify(fieldAllergyAlertService).listForAssignedVehicles(actorId, tourId);
    }

    @Test
    void listActiveTourCheckpointsDelegatesTourId() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        ActiveAttendanceCheckpointResponse checkpoint = new ActiveAttendanceCheckpointResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Gate A",
                1,
                "CHECKPOINT",
                Instant.parse("2026-08-02T01:00:00Z"),
                Instant.parse("2026-08-02T01:30:00Z"));
        when(attendanceSessionService.listActiveTourCheckpoints(actorId, tourId)).thenReturn(List.of(checkpoint));

        ApiResponse<List<ActiveAttendanceCheckpointResponse>> response =
                controller.listActiveTourCheckpoints(tourId, authentication(actorId));

        assertThat(response.message()).isEqualTo("Active tour checkpoints retrieved");
        assertThat(response.data()).containsExactly(checkpoint);
        verify(attendanceSessionService).listActiveTourCheckpoints(actorId, tourId);
    }

    @Test
    void getActiveTourItineraryDelegatesAuthenticatedActor() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        ActiveAttendanceItineraryResponse itinerary =
                new ActiveAttendanceItineraryResponse(
                        tourId,
                        List.of(UUID.randomUUID()),
                        List.of(),
                        List.of(),
                        List.of(),
                        null,
                        null,
                        null,
                        null,
                        null);
        when(attendanceSessionService.getActiveTourItinerary(actorId, tourId, null)).thenReturn(itinerary);

        ApiResponse<ActiveAttendanceItineraryResponse> response =
                controller.getActiveTourItinerary(tourId, null, authentication(actorId));

        assertThat(response.message()).isEqualTo("Active tour itinerary retrieved");
        assertThat(response.data()).isSameAs(itinerary);
        verify(attendanceSessionService).getActiveTourItinerary(actorId, tourId, null);
    }

    @Test
    void listActiveTourSessionsDelegatesTourId() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        ActiveAttendanceSessionResponse session = new ActiveAttendanceSessionResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Morning",
                "CHECKPOINT",
                "OPEN",
                Instant.parse("2026-08-02T01:00:00Z"),
                null,
                Map.of("PRESENT", 10));
        when(attendanceSessionService.listActiveTourSessions(actorId, tourId)).thenReturn(List.of(session));

        ApiResponse<List<ActiveAttendanceSessionResponse>> response =
                controller.listActiveTourSessions(tourId, authentication(actorId));

        assertThat(response.message()).isEqualTo("Active tour attendance sessions retrieved");
        assertThat(response.data()).containsExactly(session);
        verify(attendanceSessionService).listActiveTourSessions(actorId, tourId);
    }

    @Test
    void startSessionDelegatesAuthenticatedActorAndReturnsSessionSummary() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        StartAttendanceSessionRequest request = new StartAttendanceSessionRequest(
                UUID.randomUUID(),
                tourId,
                checkpointId,
                "Morning checkpoint",
                "CHECKPOINT",
                null,
                null);
        StartAttendanceSessionResponse serviceResponse = new StartAttendanceSessionResponse(
                sessionId,
                checkpointId,
                "OPEN",
                24,
                null);
        when(attendanceSessionService.startSession(eq(actorId), eq(request))).thenReturn(serviceResponse);

        ApiResponse<StartAttendanceSessionResponse> response = controller.startSession(
                request,
                authentication(actorId));

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Attendance session started");
        assertThat(response.data()).isSameAs(serviceResponse);
        assertThat(response.data().studentCount()).isEqualTo(24);
        verify(attendanceSessionService).startSession(actorId, request);
    }

    @Test
    void getResultsReturnsSessionResultsWithoutAuthenticationLookup() {
        UUID sessionId = UUID.randomUUID();
        AttendanceSessionResultsResponse serviceResponse = new AttendanceSessionResultsResponse(
                sessionId,
                "OPEN",
                Map.of("PRESENT", 12),
                List.of(new AttendanceSessionResultsResponse.RecordItem(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "Tran Binh",
                        "PRESENT",
                        "FACE",
                        new BigDecimal("0.97"),
                        null)));
        when(attendanceSessionService.getResults(sessionId)).thenReturn(serviceResponse);

        ApiResponse<AttendanceSessionResultsResponse> response = controller.getResults(sessionId);

        assertThat(response.message()).isEqualTo("Attendance results retrieved");
        assertThat(response.data().records()).hasSize(1);
        verify(attendanceSessionService).getResults(sessionId);
    }

    @Test
    void overrideRecordDelegatesManualStatusAndCheckpoint() {
        UUID actorId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID rosterStudentId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        OverrideAttendanceRecordRequest request = new OverrideAttendanceRecordRequest(
                "PRESENT",
                "Teacher confirmed at checkpoint",
                checkpointId);
        AttendanceRecordResponse serviceResponse = new AttendanceRecordResponse(
                sessionId,
                checkpointId,
                rosterStudentId,
                "PRESENT",
                "MANUAL",
                new BigDecimal("1.00"),
                request.reason(),
                Instant.parse("2026-07-18T08:15:00Z"));
        when(attendanceSessionService.overrideRecord(eq(actorId), eq(sessionId), eq(rosterStudentId), eq(request)))
                .thenReturn(serviceResponse);

        ApiResponse<AttendanceRecordResponse> response = controller.overrideRecord(
                sessionId,
                rosterStudentId,
                request,
                authentication(actorId));

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Attendance record overridden");
        assertThat(response.data().finalStatus()).isEqualTo("PRESENT");
        assertThat(response.data().method()).isEqualTo("MANUAL");
        assertThat(response.data().checkpointId()).isEqualTo(checkpointId);
        verify(attendanceSessionService).overrideRecord(actorId, sessionId, rosterStudentId, request);
    }

    @Test
    void closeSessionDelegatesAuthenticatedActorAndReturnsSummary() {
        UUID actorId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        CloseAttendanceSessionResponse serviceResponse = new CloseAttendanceSessionResponse(
                sessionId,
                "CLOSED",
                Instant.parse("2026-07-18T09:00:00Z"),
                Map.of("PRESENT", 20, "ABSENT", 2));
        when(attendanceSessionService.closeSession(actorId, sessionId)).thenReturn(serviceResponse);

        ApiResponse<CloseAttendanceSessionResponse> response = controller.closeSession(
                sessionId,
                authentication(actorId));

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Attendance session closed");
        assertThat(response.data().summary()).containsEntry("PRESENT", 20);
        assertThat(response.data().summary()).containsEntry("ABSENT", 2);
        verify(attendanceSessionService).closeSession(actorId, sessionId);
    }

    @Test
    void markCheckpointActivityDoneDelegatesAuthenticatedActor() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        CheckpointProgressResponse progress = new CheckpointProgressResponse(
                tourId, vehicleId, null, checkpointId, "Visit", null, null, List.of());
        when(attendanceSessionService.markCheckpointActivityDone(actorId, tourId, vehicleId, checkpointId))
                .thenReturn(progress);

        ApiResponse<CheckpointProgressResponse> response = controller.markCheckpointActivityDone(
                tourId, vehicleId, checkpointId, authentication(actorId));

        assertThat(response.message()).isEqualTo("Checkpoint activity marked done");
        assertThat(response.data()).isSameAs(progress);
        verify(attendanceSessionService).markCheckpointActivityDone(actorId, tourId, vehicleId, checkpointId);
    }

    private Authentication authentication(UUID actorId) {
        return new UsernamePasswordAuthenticationToken(actorId.toString(), "N/A");
    }
}
