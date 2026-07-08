package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.PreciseTelemetryDto;
import com.ventourkids.features.tracking.service.PreciseTelemetryAccessService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tracking")
public class TrackingAdminController {
    private final PreciseTelemetryAccessService preciseTelemetryAccessService;
    private final com.ventourkids.features.tracking.service.TrackingScopeService trackingScopeService;

    public TrackingAdminController(PreciseTelemetryAccessService preciseTelemetryAccessService,
                                   com.ventourkids.features.tracking.service.TrackingScopeService trackingScopeService) {
        this.preciseTelemetryAccessService = preciseTelemetryAccessService;
        this.trackingScopeService = trackingScopeService;
    }

    @GetMapping("/raw-telemetry")
    public ApiResponse<List<PreciseTelemetryDto>> rawTelemetry(
            @RequestHeader(name = "X-Tracking-Audit-Reason", required = false) String trackingAuditReason,
            @RequestHeader(name = "X-Audit-Reason", required = false) String auditReason,
            Authentication authentication) {
        String reason = trackingAuditReason != null && !trackingAuditReason.isBlank() ? trackingAuditReason : auditReason;
        boolean allowed = trackingScopeService.canViewRawTelemetry(authentication, null, reason != null && !reason.isBlank());
        return ApiResponse.success(
                "Raw telemetry",
                preciseTelemetryAccessService.latestPreciseTelemetry(allowed, reason, role(authentication)));
    }

    private String role(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .findFirst()
                .orElse(null);
    }
}
