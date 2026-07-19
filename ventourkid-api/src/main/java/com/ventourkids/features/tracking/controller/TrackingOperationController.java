package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.TrackingOperationSummaryDto;
import com.ventourkids.features.tracking.dto.OperationStaffAssignmentDto;
import com.ventourkids.features.tracking.dto.OperationStaffAssignmentRequest;
import com.ventourkids.features.tracking.service.TrackingOperationQueryService;
import com.ventourkids.features.tracking.service.TrackingStaffAssignmentService;
import com.ventourkids.features.tracking.service.TrackingSnapshotService;
import com.ventourkids.features.tracking.dto.TrackingSnapshotDto;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking")
public class TrackingOperationController {
    private final TrackingOperationQueryService queryService;
    private final TrackingStaffAssignmentService staffAssignmentService;
    private final TrackingSnapshotService snapshotService;

    public TrackingOperationController(
            TrackingOperationQueryService queryService,
            TrackingStaffAssignmentService staffAssignmentService,
            TrackingSnapshotService snapshotService) {
        this.queryService = queryService;
        this.staffAssignmentService = staffAssignmentService;
        this.snapshotService = snapshotService;
    }

    @GetMapping("/operations/{operationPlanId}/snapshot")
    public ApiResponse<TrackingSnapshotDto> snapshot(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success("Tracking snapshot",
                snapshotService.snapshot(operationPlanId, authentication));
    }

    @GetMapping("/operations")
    public ApiResponse<Page<TrackingOperationSummaryDto>> operations(
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "tourDate") Pageable pageable,
            Authentication authentication) {
        return ApiResponse.success(
                "Accessible tracking operations",
                queryService.findAccessible(authentication, keyword, pageable));
    }

    @PostMapping("/operations/{operationPlanId}/claim")
    public ApiResponse<OperationStaffAssignmentDto> claim(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success("Operation plan claimed",
                staffAssignmentService.claim(operationPlanId, authentication));
    }

    @GetMapping("/operations/{operationPlanId}/staff")
    public ApiResponse<List<OperationStaffAssignmentDto>> staff(
            @PathVariable UUID operationPlanId,
            Authentication authentication) {
        return ApiResponse.success("Operation staff assignments",
                staffAssignmentService.list(operationPlanId, authentication));
    }

    @PostMapping("/operations/{operationPlanId}/staff")
    public ApiResponse<OperationStaffAssignmentDto> assignStaff(
            @PathVariable UUID operationPlanId,
            @Valid @RequestBody OperationStaffAssignmentRequest request,
            Authentication authentication) {
        return ApiResponse.success("Operation staff assigned",
                staffAssignmentService.assign(operationPlanId, request, authentication));
    }

    @DeleteMapping("/operations/{operationPlanId}/staff/{staffAssignmentId}")
    public ApiResponse<Void> unassignStaff(
            @PathVariable UUID operationPlanId,
            @PathVariable UUID staffAssignmentId,
            Authentication authentication) {
        staffAssignmentService.unassign(operationPlanId, staffAssignmentId, authentication);
        return ApiResponse.success("Operation staff unassigned");
    }
}
