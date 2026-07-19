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
    private final com.ventourkids.features.tracking.service.TrackingScopeService trackingScopeService;

    public LocationSnapshotController(LocationSnapshotService locationSnapshotService,
                                      RouteEtaService routeEtaService,
                                      com.ventourkids.features.tracking.service.TrackingScopeService trackingScopeService) {
        this.locationSnapshotService = locationSnapshotService;
        this.routeEtaService = routeEtaService;
        this.trackingScopeService = trackingScopeService;
    }

    @GetMapping("/locations")
    public ApiResponse<List<TrackerLocationDto>> locations(
            @RequestParam UUID operationPlanId,
            Authentication authentication) {
        if (!trackingScopeService.canViewOperationPlanLocations(authentication, operationPlanId)) {
            throw new com.ventourkids.common.exception.AppException(
                    com.ventourkids.features.tracking.service.TrackingErrorCodes.LOCATION_SCOPE_DENIED,
                    "Forbidden access to operation plan locations",
                    org.springframework.http.HttpStatus.FORBIDDEN);
        }
        return ApiResponse.success(
                "Tracking locations",
                locationSnapshotService.locationsForOperationPlan(
                        operationPlanId,
                        role(authentication),
                        trackingScopeService.visibleVehicleAssignmentIds(authentication, operationPlanId)));
    }

    @GetMapping("/locations/{assignmentId}")
    public ApiResponse<TrackerLocationDto> location(
            @PathVariable UUID assignmentId,
            @RequestParam UUID operationPlanId,
            Authentication authentication) {
        if (!trackingScopeService.canViewVehicleLocation(authentication, operationPlanId, assignmentId)) {
            throw new com.ventourkids.common.exception.AppException(
                    com.ventourkids.features.tracking.service.TrackingErrorCodes.LOCATION_SCOPE_DENIED,
                    "Forbidden access to vehicle location",
                    org.springframework.http.HttpStatus.FORBIDDEN);
        }
        return ApiResponse.success(
                "Tracking location",
                locationSnapshotService.locationForAssignment(assignmentId, role(authentication)).orElse(null));
    }

    @GetMapping("/route")
    public ApiResponse<RouteEtaDto> route(
            @RequestParam UUID operationPlanId,
            @RequestParam BigDecimal originLat,
            @RequestParam BigDecimal originLng,
            @RequestParam BigDecimal destLat,
            @RequestParam BigDecimal destLng,
            Authentication authentication) {
        if (!trackingScopeService.canViewOperationPlanLocations(authentication, operationPlanId)) {
            throw new com.ventourkids.common.exception.AppException(
                    com.ventourkids.features.tracking.service.TrackingErrorCodes.LOCATION_SCOPE_DENIED,
                    "Forbidden access to operation route",
                    org.springframework.http.HttpStatus.FORBIDDEN);
        }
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
