package com.ventourkids.management.gpsdevice.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.gpsdevice.dto.ChangeTrackerStatusRequest;
import com.ventourkids.management.gpsdevice.dto.RegisterTrackerRequest;
import com.ventourkids.management.gpsdevice.dto.TrackerResponse;
import com.ventourkids.management.gpsdevice.entity.TrackerStatus;
import com.ventourkids.management.gpsdevice.service.TrackerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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
 * Tracker registry (KTBMS-RESOURCE-EDS-004). 4 trạng thái → 1 endpoint /status + transition table
 * (không cặp activate/deactivate). Permission-based (ADR-RESOURCE-00).
 */
@RestController
@RequestMapping("/api/v1/trackers")
public class TrackerController {

    private final TrackerService service;

    public TrackerController(TrackerService service) {
        this.service = service;
    }

    private static UUID actor(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('TRACKER_MANAGE')")
    public ResponseEntity<ApiResponse<TrackerResponse>> register(
            @Valid @RequestBody RegisterTrackerRequest req, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tracker registered", service.register(req, actor(authentication))));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('TRACKER_VIEW')")
    public ResponseEntity<ApiResponse<List<TrackerResponse>>> findAll(
            @RequestParam(required = false) TrackerStatus status,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(ApiResponse.success("Trackers", service.findAll(status, keyword)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('TRACKER_VIEW')")
    public ResponseEntity<ApiResponse<TrackerResponse>> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Tracker detail", service.findById(id)));
    }

    @GetMapping("/by-code/{deviceCode}")
    @PreAuthorize("hasAuthority('TRACKER_VIEW')")
    public ResponseEntity<ApiResponse<TrackerResponse>> findByCode(@PathVariable String deviceCode) {
        return ResponseEntity.ok(ApiResponse.success("Tracker detail", service.findByDeviceCode(deviceCode)));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('TRACKER_MANAGE')")
    public ResponseEntity<ApiResponse<TrackerResponse>> changeStatus(
            @PathVariable UUID id, @Valid @RequestBody ChangeTrackerStatusRequest req, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Tracker status changed",
                service.changeStatus(id, req, actor(authentication))));
    }
}
