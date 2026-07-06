package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.DeviceCredentialRotationRequest;
import com.ventourkids.features.tracking.dto.DeviceRegistrationRequest;
import com.ventourkids.features.tracking.dto.GpsDeviceDto;
import com.ventourkids.features.tracking.dto.TrackerAssignmentDto;
import com.ventourkids.features.tracking.dto.TrackerAssignmentRequest;
import com.ventourkids.features.tracking.service.DeviceRegistryService;
import com.ventourkids.features.tracking.service.TrackerAssignmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tracking")
public class TrackingDeviceAdminController {
    private final DeviceRegistryService deviceRegistryService;
    private final TrackerAssignmentService trackerAssignmentService;

    public TrackingDeviceAdminController(
            DeviceRegistryService deviceRegistryService,
            TrackerAssignmentService trackerAssignmentService) {
        this.deviceRegistryService = deviceRegistryService;
        this.trackerAssignmentService = trackerAssignmentService;
    }

    @PostMapping("/devices")
    public ResponseEntity<ApiResponse<GpsDeviceDto>> registerDevice(
            @Valid @RequestBody DeviceRegistrationRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("GPS device registered", deviceRegistryService.register(request)));
    }

    @GetMapping("/devices/{deviceCode}")
    public ApiResponse<GpsDeviceDto> device(@PathVariable String deviceCode) {
        return ApiResponse.success("GPS device", deviceRegistryService.getByDeviceCode(deviceCode));
    }

    @PatchMapping("/devices/{deviceCode}/credential")
    public ApiResponse<GpsDeviceDto> rotateCredential(
            @PathVariable String deviceCode,
            @Valid @RequestBody DeviceCredentialRotationRequest request) {
        return ApiResponse.success("GPS device credential rotated", deviceRegistryService.rotateCredential(deviceCode, request));
    }

    @PostMapping("/assignments")
    public ResponseEntity<ApiResponse<TrackerAssignmentDto>> createAssignment(
            @Valid @RequestBody TrackerAssignmentRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Tracker assignment created",
                        TrackerAssignmentDto.from(trackerAssignmentService.assign(
                                request.deviceCode(),
                                request.targetType(),
                                request.targetId(),
                                request.operationPlanId(),
                                request.selectedTrackerReason(),
                                request.schoolConfirmedAuthorization()))));
    }
}
