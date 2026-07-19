package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.DeviceRegistrationRequest;
import com.ventourkids.features.tracking.dto.DeviceProvisioningResponse;
import com.ventourkids.features.tracking.dto.GpsDeviceDto;
import com.ventourkids.features.tracking.dto.TrackerAssignmentDto;
import com.ventourkids.features.tracking.dto.TrackerAssignmentRequest;
import com.ventourkids.features.tracking.dto.TrackerReplacementRequest;
import com.ventourkids.features.tracking.dto.TrackerReplacementPreviewRequest;
import com.ventourkids.features.tracking.dto.TrackerReplacementPreviewDto;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.service.DeviceQrCodeService;
import com.ventourkids.features.tracking.service.DeviceRegistryService;
import com.ventourkids.features.tracking.service.TrackerAssignmentService;
import com.ventourkids.features.tracking.service.TrackerReplacementService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.Authentication;
import com.ventourkids.features.tracking.service.TrackingPrincipal;
import com.ventourkids.common.exception.AppException;

@RestController
@RequestMapping("/api/v1/tracking")
public class TrackingDeviceAdminController {
    private final DeviceRegistryService deviceRegistryService;
    private final TrackerAssignmentService trackerAssignmentService;
    private final TrackerReplacementService trackerReplacementService;
    private final DeviceQrCodeService deviceQrCodeService;

    public TrackingDeviceAdminController(
            DeviceRegistryService deviceRegistryService,
            TrackerAssignmentService trackerAssignmentService,
            TrackerReplacementService trackerReplacementService,
            DeviceQrCodeService deviceQrCodeService) {
        this.deviceRegistryService = deviceRegistryService;
        this.trackerAssignmentService = trackerAssignmentService;
        this.trackerReplacementService = trackerReplacementService;
        this.deviceQrCodeService = deviceQrCodeService;
    }

    @PostMapping("/devices")
    public ResponseEntity<ApiResponse<DeviceProvisioningResponse>> registerDevice(
            @Valid @RequestBody DeviceRegistrationRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("GPS device registered", deviceRegistryService.register(request)));
    }

    @GetMapping("/devices")
    public ApiResponse<Page<GpsDeviceDto>> devices(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) DeviceCredentialStatus credentialStatus,
            @RequestParam(required = false) TrackerState trackerState,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.success(
                "GPS devices",
                deviceRegistryService.listDevices(keyword, credentialStatus, trackerState, pageable));
    }

    @GetMapping("/devices/{deviceCode}")
    public ApiResponse<GpsDeviceDto> device(@PathVariable String deviceCode) {
        return ApiResponse.success("GPS device", deviceRegistryService.getByDeviceCode(deviceCode));
    }

    @GetMapping("/devices/{deviceCode}/provisioning-bundle")
    public ApiResponse<DeviceProvisioningResponse> provisioningBundle(@PathVariable String deviceCode) {
        return ApiResponse.success(
                "GPS provisioning bundle",
                deviceRegistryService.revealProvisioningBundle(deviceCode));
    }

    @PatchMapping("/devices/{deviceCode}/credential")
    public ApiResponse<DeviceProvisioningResponse> rotateCredential(@PathVariable String deviceCode) {
        return ApiResponse.success("GPS device credential rotated", deviceRegistryService.rotateCredential(deviceCode));
    }

    @PostMapping("/devices/{deviceCode}/broker-sync/retry")
    public ApiResponse<GpsDeviceDto> retryBrokerSync(@PathVariable String deviceCode) {
        return ApiResponse.success(
                "GPS broker synchronization queued",
                deviceRegistryService.retryBrokerSync(deviceCode));
    }

    @PostMapping("/devices/{deviceCode}/revoke")
    public ApiResponse<GpsDeviceDto> revoke(@PathVariable String deviceCode) {
        return ApiResponse.success("GPS device revoked", deviceRegistryService.revoke(deviceCode));
    }

    @PostMapping("/assignments")
    public ResponseEntity<ApiResponse<TrackerAssignmentDto>> createAssignment(
            @Valid @RequestBody TrackerAssignmentRequest request,
            Authentication authentication) {
        TrackingPrincipal operator = TrackingPrincipal.from(authentication)
                .orElseThrow(() -> new AppException(
                        com.ventourkids.features.tracking.service.TrackingErrorCodes.LOCATION_SCOPE_DENIED,
                        "Tracking assignment scope denied",
                        HttpStatus.FORBIDDEN));
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Tracker assignment created",
                        TrackerAssignmentDto.from(trackerAssignmentService.assignByOperator(
                                request.deviceCode(),
                                request.targetType(),
                                request.targetId(),
                                request.operationPlanId(),
                                request.selectedTrackerReason(),
                                request.schoolConfirmedAuthorization(),
                                operator))));
    }

    @PostMapping("/assignments/{assignmentId}/replace-device")
    public ApiResponse<TrackerAssignmentDto> replaceAssignmentDevice(
            @PathVariable java.util.UUID assignmentId,
            @Valid @RequestBody TrackerReplacementRequest request,
            Authentication authentication) {
        String newDeviceCode = deviceQrCodeService.verifiedDeviceCodeFrom(request.newDeviceQrPayload());
        return ApiResponse.success(
                "Tracker device replaced",
                TrackerAssignmentDto.from(trackerReplacementService.replace(
                        assignmentId,
                        newDeviceCode,
                        TrackingPrincipal.from(authentication).orElse(null),
                        request.reason())));
    }

    @PostMapping("/assignments/{assignmentId}/replacement-preview")
    public ApiResponse<TrackerReplacementPreviewDto> previewReplacement(
            @PathVariable java.util.UUID assignmentId,
            @Valid @RequestBody TrackerReplacementPreviewRequest request,
            Authentication authentication) {
        String newDeviceCode = deviceQrCodeService.verifiedDeviceCodeFrom(request.newDeviceQrPayload());
        return ApiResponse.success(
                "Tracker replacement preview",
                trackerReplacementService.preview(
                        assignmentId,
                        newDeviceCode,
                        TrackingPrincipal.from(authentication).orElse(null)));
    }
}
