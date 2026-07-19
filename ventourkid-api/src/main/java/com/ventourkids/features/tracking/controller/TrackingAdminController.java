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
import java.util.UUID;
import org.springframework.web.bind.annotation.RequestParam;
import com.ventourkids.features.tracking.service.TrackingPrincipal;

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
            @RequestParam UUID operationPlanId,
            @RequestHeader(name = "X-Tracking-Audit-Reason", required = false) String trackingAuditReason,
            @RequestHeader(name = "X-Audit-Reason", required = false) String auditReason,
            Authentication authentication) {
        String reason = trackingAuditReason != null && !trackingAuditReason.isBlank() ? trackingAuditReason : auditReason;
        boolean allowed = trackingScopeService.canViewRawTelemetry(
                authentication, operationPlanId, reason != null && !reason.isBlank());
        TrackingPrincipal principal = TrackingPrincipal.from(authentication).orElse(null);
        return ApiResponse.success(
                "Raw telemetry",
                preciseTelemetryAccessService.latestPreciseTelemetry(operationPlanId, allowed, reason,
                        principal == null ? null : principal.accountId(),
                        principal == null ? role(authentication) : principal.role()));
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
