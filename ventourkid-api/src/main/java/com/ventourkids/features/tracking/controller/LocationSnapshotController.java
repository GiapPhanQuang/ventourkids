package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.TrackingContractDto.TrackerLocationView;
import com.ventourkids.features.tracking.service.TrackingSnapshotService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking")
@RequiredArgsConstructor
public class LocationSnapshotController {

    private final TrackingSnapshotService trackingSnapshotService;

    @GetMapping("/locations")
    public ApiResponse<List<TrackerLocationView>> locations(
            @RequestParam UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success("Tracking locations",
                trackingSnapshotService.locationsForPlan(operationPlanId, authentication));
    }

    @GetMapping("/locations/{assignmentId}")
    public ApiResponse<TrackerLocationView> location(
            @PathVariable UUID assignmentId,
            @RequestParam(required = false) UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success("Tracking location",
                trackingSnapshotService.locationForAssignment(assignmentId, authentication));
    }

}
