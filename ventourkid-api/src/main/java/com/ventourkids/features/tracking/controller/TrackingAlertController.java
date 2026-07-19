package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.ResolveTrackingAlertRequest;
import com.ventourkids.features.tracking.dto.TrackingAlertDto;
import com.ventourkids.features.tracking.dto.TrackingSosRequest;
import com.ventourkids.features.tracking.entity.TrackingAlertStatus;
import com.ventourkids.features.tracking.service.TrackingAlertOperationService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking/operations/{operationPlanId}")
public class TrackingAlertController {
    private final TrackingAlertOperationService alertService;

    public TrackingAlertController(TrackingAlertOperationService alertService) {
        this.alertService = alertService;
    }

    @GetMapping("/alerts")
    public ApiResponse<Page<TrackingAlertDto>> alerts(
            @PathVariable UUID operationPlanId,
            @RequestParam(required = false) TrackingAlertStatus status,
            @PageableDefault(size = 20, sort = "lastOccurredAt", direction = Sort.Direction.DESC)
            Pageable pageable,
            Authentication authentication) {
        return ApiResponse.success("Tracking alerts",
                alertService.list(operationPlanId, status, pageable, authentication));
    }

    @PostMapping("/alerts/{alertId}/acknowledge")
    public ApiResponse<TrackingAlertDto> acknowledge(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID alertId,
            Authentication authentication) {
        return ApiResponse.success("Tracking alert acknowledged",
                alertService.acknowledge(operationPlanId, alertId, authentication));
    }

    @PostMapping("/alerts/{alertId}/resolve")
    public ApiResponse<TrackingAlertDto> resolve(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID alertId,
            @Valid @RequestBody ResolveTrackingAlertRequest request,
            Authentication authentication) {
        return ApiResponse.success("Tracking alert resolved",
                alertService.resolve(operationPlanId, alertId, request.note(), authentication));
    }

    @PostMapping("/sos")
    public ApiResponse<TrackingAlertDto> sos(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody TrackingSosRequest request,
            Authentication authentication) {
        return ApiResponse.success("SOS created",
                alertService.sos(operationPlanId, request, authentication));
    }
}
