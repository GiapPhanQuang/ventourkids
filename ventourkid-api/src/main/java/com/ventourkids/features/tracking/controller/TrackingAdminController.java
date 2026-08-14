package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.DeviceDto.*;
import com.ventourkids.features.tracking.dto.TrackerBackupCustodyDto.BackupAssignmentResponse;
import com.ventourkids.features.tracking.dto.TrackerBackupCustodyDto.AvailableBackupDeviceResponse;
import com.ventourkids.features.tracking.dto.TrackerBackupCustodyDto.HandoverRequest;
import com.ventourkids.features.tracking.service.TrackerAssignmentService;
import com.ventourkids.features.tracking.service.TrackerBackupCustodyService;
import com.ventourkids.features.tracking.service.TrackerReplacementService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking/assignments")
@RequiredArgsConstructor
public class TrackingAdminController {

    private final TrackerAssignmentService trackerAssignmentService;
    private final TrackerReplacementService trackerReplacementService;
    private final TrackerBackupCustodyService trackerBackupCustodyService;

    @GetMapping("/available-backup-devices")
    @PreAuthorize("hasAuthority('TRACKING_ASSIGN')")
    public ApiResponse<List<AvailableBackupDeviceResponse>> listAvailableBackupDevices() {
        return ApiResponse.success("Available backup devices", trackerBackupCustodyService.listAvailableDevices());
    }

    @PostMapping("/backup-custody")
    public ApiResponse<List<BackupAssignmentResponse>> handOverBackups(
            @RequestBody HandoverRequest request, Authentication authentication) {
        return ApiResponse.success("Backup devices handed over", trackerBackupCustodyService.handOver(request, actorId(authentication)));
    }

    @GetMapping("/operations/{operationPlanId}/backup-custody")
    public ApiResponse<List<BackupAssignmentResponse>> listBackupCustody(@PathVariable UUID operationPlanId) {
        return ApiResponse.success("Backup devices in custody", trackerBackupCustodyService.listForPlan(operationPlanId));
    }

    @GetMapping("/operations/{operationPlanId}/my-backup-custody")
    @PreAuthorize("hasRole('TOUR_GUIDE')")
    public ApiResponse<List<BackupAssignmentResponse>> listMyBackupCustody(
            @PathVariable UUID operationPlanId, Authentication authentication) {
        return ApiResponse.success("My backup devices", trackerBackupCustodyService.listForGuide(operationPlanId, actorId(authentication)));
    }

    @PostMapping
    public ApiResponse<TrackerAssignmentResponse> assignTracker(
            @RequestBody AssignTrackerRequest request,
            Authentication authentication) {
        return ApiResponse.success("Tracker assigned",
                trackerAssignmentService.assignTracker(request, actorId(authentication)));
    }

    @DeleteMapping("/{assignmentId}")
    public ApiResponse<Void> unassignTracker(@PathVariable UUID assignmentId) {
        trackerAssignmentService.unassignTracker(assignmentId);
        return ApiResponse.success("Tracker unassigned");
    }

    @GetMapping("/operations/{operationPlanId}")
    public ApiResponse<List<TrackerAssignmentResponse>> getAssignmentsByPlan(@PathVariable UUID operationPlanId) {
        return ApiResponse.success("Tracker assignments",
                trackerAssignmentService.getAssignmentsByOperationPlan(operationPlanId));
    }

    @PostMapping("/replace")
    public ApiResponse<TrackerAssignmentResponse> replaceTracker(
            @RequestBody ReplaceTrackerRequest request,
            Authentication authentication) {
        normalizeReplaceRequest(request);
        return ApiResponse.success("Tracker replaced",
                trackerReplacementService.replaceTracker(request, actorId(authentication)));
    }

    @PostMapping("/{assignmentId}/replacement-preview")
    public ApiResponse<Map<String, Object>> replacementPreview(
            @PathVariable UUID assignmentId,
            @RequestBody ReplaceTrackerRequest request,
            Authentication authentication) {
        normalizeReplaceRequest(request);
        request.setCurrentAssignmentId(assignmentId);
        return ApiResponse.success("Replacement preview",
                trackerReplacementService.previewReplacement(request, actorId(authentication)));
    }

    @PostMapping("/{assignmentId}/replace-device")
    public ApiResponse<TrackerAssignmentResponse> replaceDevice(
            @PathVariable UUID assignmentId,
            @RequestBody ReplaceTrackerRequest request,
            Authentication authentication) {
        normalizeReplaceRequest(request);
        request.setCurrentAssignmentId(assignmentId);
        return ApiResponse.success("Tracker replaced",
                trackerReplacementService.replaceTracker(request, actorId(authentication)));
    }

    private void normalizeReplaceRequest(ReplaceTrackerRequest request) {
        if (request.getQrCodeToken() == null && request.getNewDeviceQrPayload() != null) {
            request.setQrCodeToken(request.getNewDeviceQrPayload());
        }
        if (request.getReplacementReason() == null && request.getReason() != null) {
            request.setReplacementReason(request.getReason());
        }
    }

    private UUID actorId(Authentication authentication) {
        return authentication == null ? null : UUID.fromString(authentication.getName());
    }
}
