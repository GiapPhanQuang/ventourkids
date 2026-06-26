package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.RouteEtaDto;
import com.ventourkids.features.tracking.dto.TrackerLocationDto;
import com.ventourkids.features.tracking.service.LocationSnapshotService;
import com.ventourkids.features.tracking.service.RouteEtaService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking")
public class LocationSnapshotController {
    private final LocationSnapshotService locationSnapshotService;
    private final RouteEtaService routeEtaService;

    public LocationSnapshotController(LocationSnapshotService locationSnapshotService, RouteEtaService routeEtaService) {
        this.locationSnapshotService = locationSnapshotService;
        this.routeEtaService = routeEtaService;
    }

    @GetMapping("/locations")
    public ApiResponse<List<TrackerLocationDto>> locations(
            @RequestParam UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success(
                "Tracking locations",
                locationSnapshotService.locationsForOperationPlan(operationPlanId, role(authentication)));
    }

    @GetMapping("/locations/{assignmentId}")
    public ApiResponse<TrackerLocationDto> location(
            @PathVariable UUID assignmentId,
            Authentication authentication) {
        return ApiResponse.success(
                "Tracking location",
                locationSnapshotService.locationForAssignment(assignmentId, role(authentication)).orElse(null));
    }

    @GetMapping("/route")
    public ApiResponse<RouteEtaDto> route(
            @RequestParam BigDecimal originLat,
            @RequestParam BigDecimal originLng,
            @RequestParam BigDecimal destLat,
            @RequestParam BigDecimal destLng) {
        return ApiResponse.success(
                "Route ETA",
                routeEtaService.routeEta(originLat, originLng, destLat, destLng));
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
