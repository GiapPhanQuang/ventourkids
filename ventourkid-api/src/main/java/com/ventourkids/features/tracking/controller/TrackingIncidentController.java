package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.CreateTrackingIncidentRequest;
import com.ventourkids.features.tracking.dto.IncidentSnapshotDto;
import com.ventourkids.features.tracking.dto.ResolveTrackingIncidentRequest;
import com.ventourkids.features.tracking.dto.TrackingIncidentDto;
import com.ventourkids.features.tracking.service.TrackingIncidentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking/operations/{operationPlanId}/incidents")
public class TrackingIncidentController {
    private final TrackingIncidentService incidentService;

    public TrackingIncidentController(TrackingIncidentService incidentService) {
        this.incidentService = incidentService;
    }

    @GetMapping
    public ApiResponse<Page<TrackingIncidentDto>> incidents(
            @PathVariable UUID operationPlanId,
            @PageableDefault(size = 20, sort = "incidentTime", direction = Sort.Direction.DESC)
            Pageable pageable,
            Authentication authentication) {
        return ApiResponse.success("Tracking incidents",
                incidentService.list(operationPlanId, pageable, authentication));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<TrackingIncidentDto>> create(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody CreateTrackingIncidentRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Tracking incident created",
                incidentService.create(operationPlanId, request, authentication)));
    }

    @PostMapping("/{incidentId}/acknowledge")
    public ApiResponse<TrackingIncidentDto> acknowledge(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID incidentId,
            Authentication authentication) {
        return ApiResponse.success("Tracking incident acknowledged",
                incidentService.acknowledge(operationPlanId, incidentId, authentication));
    }

    @PostMapping("/{incidentId}/resolve")
    public ApiResponse<TrackingIncidentDto> resolve(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID incidentId,
            @Valid @RequestBody ResolveTrackingIncidentRequest request,
            Authentication authentication) {
        return ApiResponse.success("Tracking incident resolved",
                incidentService.resolve(operationPlanId, incidentId, request.note(), authentication));
    }

    @GetMapping("/{incidentId}/snapshot")
    public ApiResponse<IncidentSnapshotDto> snapshot(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID incidentId,
            @RequestHeader("X-Audit-Reason") String reason,
            Authentication authentication) {
        return ApiResponse.success("Encrypted incident tracking snapshot",
                incidentService.snapshot(operationPlanId, incidentId, reason, authentication));
    }
}
