package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.OpsDto.AcknowledgeAlertRequest;
import com.ventourkids.features.tracking.dto.OpsDto.ResolveAlertRequest;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.service.TrackingAlertService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking")
@RequiredArgsConstructor
public class TrackingAlertController {

    private final TrackingAlertService trackingAlertService;

    @GetMapping("/operations/{operationPlanId}/alerts")
    public ApiResponse<List<TrackingAlert>> getAlerts(
            @PathVariable UUID operationPlanId,
            @RequestParam(required = false) String status,
            Authentication authentication) {
        return ApiResponse.success("Tracking alerts",
                trackingAlertService.getAlertsByPlan(operationPlanId, status));
    }

    @PostMapping("/operations/{operationPlanId}/alerts/{alertId}/acknowledge")
    public ApiResponse<TrackingAlert> acknowledgeAlert(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID alertId,
            Authentication authentication) {
        AcknowledgeAlertRequest request = AcknowledgeAlertRequest.builder().alertId(alertId).build();
        return ApiResponse.success("Alert acknowledged",
                trackingAlertService.acknowledgeAlert(request, actorId(authentication)));
    }

    @PostMapping("/operations/{operationPlanId}/alerts/{alertId}/resolve")
    public ApiResponse<TrackingAlert> resolveAlert(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID alertId,
            @RequestBody(required = false) ResolveAlertRequest body,
            Authentication authentication) {
        ResolveAlertRequest request = ResolveAlertRequest.builder()
                .alertId(alertId)
                .resolutionNote(resolveNote(body))
                .build();
        return ApiResponse.success("Alert resolved",
                trackingAlertService.resolveAlert(request, actorId(authentication)));
    }

    @PostMapping("/alerts/ack")
    public ApiResponse<TrackingAlert> acknowledgeAlertLegacy(
            @RequestBody AcknowledgeAlertRequest request,
            Authentication authentication) {
        return ApiResponse.success("Alert acknowledged",
                trackingAlertService.acknowledgeAlert(request, actorId(authentication)));
    }

    @PostMapping("/alerts/resolve")
    public ApiResponse<TrackingAlert> resolveAlertLegacy(
            @RequestBody ResolveAlertRequest request,
            Authentication authentication) {
        if (request.getResolutionNote() == null && request.getNote() != null) {
            request.setResolutionNote(request.getNote());
        }
        return ApiResponse.success("Alert resolved",
                trackingAlertService.resolveAlert(request, actorId(authentication)));
    }

    private UUID actorId(Authentication authentication) {
        return authentication == null ? null : UUID.fromString(authentication.getName());
    }

    private String resolveNote(ResolveAlertRequest body) {
        if (body == null) {
            return null;
        }
        if (body.getResolutionNote() != null) {
            return body.getResolutionNote();
        }
        return body.getNote();
    }
}
