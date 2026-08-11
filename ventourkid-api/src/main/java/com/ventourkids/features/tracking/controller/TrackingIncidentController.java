package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.OpsDto.CreateIncidentRequest;
import com.ventourkids.features.tracking.entity.IncidentReport;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.service.TrackingAlertService;
import com.ventourkids.features.tracking.service.TrackingIncidentService;
import com.ventourkids.management.incidentreview.dto.ResolveIncidentRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking")
@RequiredArgsConstructor
public class TrackingIncidentController {

    private final TrackingIncidentService trackingIncidentService;
    private final TrackingAlertService trackingAlertService;

    @PostMapping("/incidents")
    public ApiResponse<IncidentReport> createIncident(
            @RequestBody CreateIncidentRequest request,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            Authentication authentication) {
        applyIdempotencyHeader(request, idempotencyKey);
        return ApiResponse.success("Incident created",
                trackingIncidentService.createIncident(request, actorId(authentication)));
    }

    @PostMapping("/operations/{operationPlanId}/incidents")
    public ApiResponse<IncidentReport> createIncidentForOperation(
            @PathVariable UUID operationPlanId,
            @RequestBody CreateIncidentRequest request,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            Authentication authentication) {
        request.setOperationPlanId(operationPlanId);
        applyIdempotencyHeader(request, idempotencyKey);
        return ApiResponse.success("Incident created",
                trackingIncidentService.createIncident(request, actorId(authentication)));
    }

    @GetMapping("/operations/{operationPlanId}/incidents")
    public ApiResponse<List<IncidentReport>> getIncidents(@PathVariable UUID operationPlanId) {
        return ApiResponse.success("Incidents",
                trackingIncidentService.getIncidentsByPlan(operationPlanId));
    }

    @PostMapping("/incidents/{incidentId}/resolve")
    public ApiResponse<IncidentReport> resolveIncident(
            @PathVariable UUID incidentId,
            @RequestParam(required = false) String note,
            @RequestBody(required = false) ResolveIncidentRequest body,
            Authentication authentication) {
        String resolutionNote = body != null && StringUtils.hasText(body.getResolutionNote())
                ? body.getResolutionNote()
                : note;
        return ApiResponse.success("Incident resolved",
                trackingIncidentService.resolveIncident(incidentId, resolutionNote, actorId(authentication)));
    }

    @PostMapping("/operations/{operationPlanId}/sos")
    public ApiResponse<TrackingAlert> sendSos(
            @PathVariable UUID operationPlanId,
            @RequestBody SosRequest request,
            Authentication authentication) {
        TrackingAlert alert = trackingAlertService.raiseSos(
                operationPlanId,
                request.getAssignmentId(),
                request.getMessage(),
                actorId(authentication));
        return ApiResponse.success("SOS accepted", alert);
    }

    private UUID actorId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            throw new IllegalArgumentException("Authentication required");
        }
        return UUID.fromString(authentication.getName());
    }

    private void applyIdempotencyHeader(CreateIncidentRequest request, String idempotencyKey) {
        if (!StringUtils.hasText(request.getIdempotencyKey()) && StringUtils.hasText(idempotencyKey)) {
            request.setIdempotencyKey(idempotencyKey.trim());
        }
    }

    @Data
    public static class SosRequest {
        private UUID assignmentId;
        private String message;
        private Boolean confirmed;
    }
}
