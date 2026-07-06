package com.ventourkids.management.activity.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.activity.dto.ActivityResponse;
import com.ventourkids.management.activity.dto.CreateActivityRequest;
import com.ventourkids.management.activity.dto.UpdateActivityRequest;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.service.ActivityService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Catalog activity management endpoints (KTBMS-ACTIVITY-EDS-001 §9.1).
 * Permission-based authorization (ADR-05); no DELETE by design.
 */
@RestController
@RequestMapping("/api/v1")
public class ActivityController {

    private final ActivityService activityService;

    public ActivityController(ActivityService activityService) {
        this.activityService = activityService;
    }

    @PostMapping("/activities")
    @PreAuthorize("hasAuthority('ACTIVITY_MANAGE')")
    public ResponseEntity<ApiResponse<ActivityResponse>> create(@Valid @RequestBody CreateActivityRequest req,
            Authentication authentication) {
        ActivityResponse response = activityService.create(req, actorAccountId(authentication));
        return ResponseEntity.status(201).body(ApiResponse.success("Activity created successfully", response));
    }

    @GetMapping("/activities")
    @PreAuthorize("hasAuthority('ACTIVITY_VIEW')")
    public ResponseEntity<ApiResponse<List<ActivityResponse>>> findAll(
            @RequestParam(required = false) ActivityStatus status,
            @RequestParam(required = false) UUID destinationId,
            @RequestParam(required = false) String keyword) {
        List<ActivityResponse> response = activityService.findAll(status, destinationId, keyword);
        return ResponseEntity.ok(ApiResponse.success("Activities retrieved successfully", response));
    }

    @GetMapping("/activities/{id}")
    @PreAuthorize("hasAuthority('ACTIVITY_VIEW')")
    public ResponseEntity<ApiResponse<ActivityResponse>> findById(@PathVariable UUID id) {
        ActivityResponse response = activityService.findById(id);
        return ResponseEntity.ok(ApiResponse.success("Activity retrieved successfully", response));
    }

    /**
     * Convenience listing per destination — lives here (Activity module), only
     * the path differs (KTBMS-ACTIVITY-EDS-001 §9.1 note).
     */
    @GetMapping("/destinations/{destinationId}/activities")
    @PreAuthorize("hasAuthority('ACTIVITY_VIEW')")
    public ResponseEntity<ApiResponse<List<ActivityResponse>>> findByDestination(@PathVariable UUID destinationId) {
        List<ActivityResponse> response = activityService.findAll(null, destinationId, null);
        return ResponseEntity.ok(ApiResponse.success("Activities retrieved successfully", response));
    }

    @PatchMapping("/activities/{id}")
    @PreAuthorize("hasAuthority('ACTIVITY_MANAGE')")
    public ResponseEntity<ApiResponse<ActivityResponse>> update(@PathVariable UUID id,
            @Valid @RequestBody UpdateActivityRequest req, Authentication authentication) {
        ActivityResponse response = activityService.update(id, req, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Activity updated successfully", response));
    }

    @PatchMapping("/activities/{id}/activate")
    @PreAuthorize("hasAuthority('ACTIVITY_MANAGE')")
    public ResponseEntity<ApiResponse<ActivityResponse>> activate(@PathVariable UUID id,
            Authentication authentication) {
        ActivityResponse response = activityService.activate(id, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Activity activated successfully", response));
    }

    @PatchMapping("/activities/{id}/deactivate")
    @PreAuthorize("hasAuthority('ACTIVITY_MANAGE')")
    public ResponseEntity<ApiResponse<ActivityResponse>> deactivate(@PathVariable UUID id,
            Authentication authentication) {
        ActivityResponse response = activityService.deactivate(id, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Activity deactivated successfully", response));
    }

    private UUID actorAccountId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
