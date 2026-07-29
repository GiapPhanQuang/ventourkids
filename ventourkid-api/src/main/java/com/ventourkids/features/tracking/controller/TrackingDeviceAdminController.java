package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.DeviceDto.DeviceProvisioningResult;
import com.ventourkids.features.tracking.dto.DeviceDto.RegisterDeviceRequest;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.service.DeviceQrCodeService;
import com.ventourkids.features.tracking.service.DeviceRegistryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tracking/devices")
@RequiredArgsConstructor
public class TrackingDeviceAdminController {

    private final DeviceRegistryService deviceRegistryService;
    private final DeviceQrCodeService deviceQrCodeService;

    @GetMapping
    public ApiResponse<Page<GpsDevice>> listDevices(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String credentialStatus,
            @RequestParam(required = false) String trackerState,
            @PageableDefault(size = 10) Pageable pageable) {
        return ApiResponse.success("Devices",
                deviceRegistryService.search(keyword, credentialStatus, trackerState, pageable));
    }

    /** Danh sách thiết bị sẵn sàng để gán (trackerState=UNASSIGNED, credentialStatus=ACTIVE). */
    @GetMapping("/available")
    public ApiResponse<Page<GpsDevice>> listAvailableDevices(
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success("Available devices",
                deviceRegistryService.search(keyword, "ACTIVE", "UNASSIGNED", pageable));
    }

    @PostMapping
    public ApiResponse<DeviceProvisioningResult> registerDevice(@RequestBody RegisterDeviceRequest request) {
        return ApiResponse.success("Device registered", deviceRegistryService.registerDevice(request));
    }

    @GetMapping("/{deviceCode}")
    public ApiResponse<GpsDevice> getDevice(@PathVariable String deviceCode) {
        return ApiResponse.success("Device", deviceRegistryService.getDeviceByCode(deviceCode));
    }

    @PatchMapping("/{deviceCode}/credential")
    public ApiResponse<DeviceProvisioningResult> rotateCredential(@PathVariable String deviceCode) {
        return ApiResponse.success("Credential rotated", deviceRegistryService.rotateCredential(deviceCode));
    }

    @GetMapping("/{deviceCode}/provisioning-bundle")
    public ApiResponse<DeviceProvisioningResult> getProvisioningBundle(@PathVariable String deviceCode) {
        return ApiResponse.success("Provisioning bundle", deviceRegistryService.revealProvisioningBundle(deviceCode));
    }

    @GetMapping("/{deviceCode}/qr")
    public ApiResponse<String> getDeviceQrToken(@PathVariable String deviceCode) {
        GpsDevice device = deviceRegistryService.getDeviceByCode(deviceCode);
        return ApiResponse.success("Device QR token", deviceQrCodeService.generateQrToken(device.getId()));
    }

    @PostMapping("/{deviceCode}/broker-sync/retry")
    public ApiResponse<GpsDevice> retryBrokerSync(@PathVariable String deviceCode) {
        return ApiResponse.success("Broker sync retry queued", deviceRegistryService.retryBrokerSync(deviceCode));
    }

    @PostMapping("/{deviceCode}/revoke")
    public ApiResponse<GpsDevice> revokeDevice(@PathVariable String deviceCode) {
        return ApiResponse.success("Device revoked", deviceRegistryService.revokeDevice(deviceCode));
    }
}
