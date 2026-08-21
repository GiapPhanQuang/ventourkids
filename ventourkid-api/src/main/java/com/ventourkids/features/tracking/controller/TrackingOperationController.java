package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.TrackingContractDto.StaffClaimResponse;
import com.ventourkids.features.tracking.dto.TrackingContractDto.TrackerLocationView;
import com.ventourkids.features.tracking.dto.TrackingContractDto.TrackingSnapshotResponse;
import com.ventourkids.features.tracking.service.GuideLocationSnapshotService;
import com.ventourkids.features.tracking.service.TrackingOperationQueryService;
import com.ventourkids.features.tracking.service.TrackingStaffService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking")
@RequiredArgsConstructor
public class TrackingOperationController {
    private final TrackingStaffService trackingStaffService;
    private final TrackingOperationQueryService trackingOperationQueryService;
    private final GuideLocationSnapshotService guideLocationSnapshotService;

    @GetMapping("/operations")
    public ApiResponse<Map<String, Object>> operations(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "20") int size,
            Authentication authentication) {
        return ApiResponse.success(
                "Accessible tracking operations",
                trackingOperationQueryService.listAccessibleOperations(authentication, keyword, page, size));
    }

    @GetMapping("/operations/{operationPlanId}/snapshot")
    public ApiResponse<TrackingSnapshotResponse> snapshot(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success(
                "Tracking snapshot",
                guideLocationSnapshotService.snapshot(operationPlanId, authentication));
    }

    @GetMapping("/locations")
    public ApiResponse<List<TrackerLocationView>> locations(
            @RequestParam UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success(
                "Guide locations",
                guideLocationSnapshotService.locationsForPlan(operationPlanId, authentication));
    }

    @PostMapping("/operations/{operationPlanId}/claim")
    public ApiResponse<StaffClaimResponse> claim(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        UUID accountId = UUID.fromString(authentication.getName());
        String role = authentication.getAuthorities().stream()
                .findFirst()
                .map(Object::toString)
                .orElse("STAFF");
        return ApiResponse.success("Operation plan claimed",
                trackingStaffService.claim(operationPlanId, accountId, role));
    }

    @GetMapping("/operations/{operationPlanId}/staff")
    public ApiResponse<String> staff(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success("Operation staff assignments",
                trackingStaffService.listStaffJson(operationPlanId));
    }
}
