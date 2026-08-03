package com.ventourkids.features.offline.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.attendance.dto.OfflineSyncRequest;
import com.ventourkids.features.attendance.dto.OfflineSyncResponse;
import com.ventourkids.features.attendance.service.AttendanceSessionService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OfflineSyncControllerTest {
    private final AttendanceSessionService attendanceSessionService = mock(AttendanceSessionService.class);
    private final OfflineSyncController controller = new OfflineSyncController(attendanceSessionService);

    @Test
    void syncOfflineDelegatesAuthenticatedActorAndReturnsConflictSummary() {
        UUID actorId = UUID.randomUUID();
        OfflineSyncRequest request = new OfflineSyncRequest(List.of(new OfflineSyncRequest.RecordItem(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "PRESENT",
                Instant.parse("2026-08-02T01:15:00Z"),
                "Offline scan")));
        OfflineSyncResponse serviceResponse = new OfflineSyncResponse(
                1,
                0,
                List.of(new OfflineSyncResponse.RecordResult(
                        request.records().get(0).attendanceSessionId(),
                        request.records().get(0).rosterStudentId(),
                        "SYNCED")));
        when(attendanceSessionService.syncOffline(actorId, request)).thenReturn(serviceResponse);

        ApiResponse<OfflineSyncResponse> response = controller.syncOffline(request, authentication(actorId));

        assertThat(response.message()).isEqualTo("Offline commands processed");
        assertThat(response.data().synced()).isEqualTo(1);
        verify(attendanceSessionService).syncOffline(actorId, request);
    }

    private Authentication authentication(UUID actorId) {
        return new UsernamePasswordAuthenticationToken(actorId.toString(), "N/A");
    }
}
