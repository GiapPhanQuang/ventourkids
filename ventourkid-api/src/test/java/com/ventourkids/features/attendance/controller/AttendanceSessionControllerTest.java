package com.ventourkids.features.attendance.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.attendance.dto.AttendanceRecordResponse;
import com.ventourkids.features.attendance.dto.CloseAttendanceSessionResponse;
import com.ventourkids.features.attendance.dto.OverrideAttendanceRecordRequest;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionRequest;
import com.ventourkids.features.attendance.dto.StartAttendanceSessionResponse;
import com.ventourkids.features.attendance.service.AttendanceSessionService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AttendanceSessionControllerTest {
    private final AttendanceSessionService attendanceSessionService = mock(AttendanceSessionService.class);
    private final AttendanceSessionController controller = new AttendanceSessionController(attendanceSessionService);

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

    private Authentication authentication(UUID actorId) {
        return new UsernamePasswordAuthenticationToken(actorId.toString(), "N/A");
    }
}
