package com.ventourkids.features.offline.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.attendance.dto.OfflineSyncRequest;
import com.ventourkids.features.attendance.dto.OfflineSyncResponse;
import com.ventourkids.features.attendance.security.AttendanceSecurityExpressions;
import com.ventourkids.features.attendance.service.AttendanceSessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Offline Sync", description = "Field command sync for offline mobile workflows")
@RestController
@RequestMapping("/api/v1/offline")
public class OfflineSyncController {
    private static final String CAN_SYNC_OFFLINE =
            "(" + AttendanceSecurityExpressions.CAN_OPERATE_ATTENDANCE + ")"
                    + " or hasAnyAuthority('INCIDENT_REPORT', 'INCIDENT_MANAGE', 'TRACKING_INCIDENT_MANAGE')";

    private final AttendanceSessionService attendanceSessionService;

    public OfflineSyncController(AttendanceSessionService attendanceSessionService) {
        this.attendanceSessionService = attendanceSessionService;
    }

    @Operation(summary = "Sync offline field commands")
    @PostMapping("/sync")
    @PreAuthorize(CAN_SYNC_OFFLINE)
    public ApiResponse<OfflineSyncResponse> syncOffline(
            @Valid @RequestBody OfflineSyncRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Offline commands processed",
                attendanceSessionService.syncOffline(actorId(authentication), request));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
