package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.DeviceDto.DeviceCredentialResponse;
import com.ventourkids.features.tracking.dto.DeviceDto.RegisterDeviceRequest;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.service.DeviceQrCodeService;
import com.ventourkids.features.tracking.service.DeviceRegistryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking/devices")
@RequiredArgsConstructor
public class TrackingDeviceAdminController {

    private final DeviceRegistryService deviceRegistryService;
    private final DeviceQrCodeService deviceQrCodeService;

    @PostMapping("/register")
    public ApiResponse<DeviceCredentialResponse> registerDevice(@RequestBody RegisterDeviceRequest request) {
        return ApiResponse.success("Device registered", deviceRegistryService.registerDevice(request));
    }

    @GetMapping
    public ApiResponse<List<GpsDevice>> getAllDevices() {
        return ApiResponse.success("Devices", deviceRegistryService.getAllDevices());
    }

    @GetMapping("/{deviceId}")
    public ApiResponse<GpsDevice> getDevice(@PathVariable UUID deviceId) {
        return ApiResponse.success("Device", deviceRegistryService.getDeviceById(deviceId));
    }

    @GetMapping("/{deviceId}/qr")
    public ApiResponse<String> getDeviceQrToken(@PathVariable UUID deviceId) {
        return ApiResponse.success("Device QR token", deviceQrCodeService.generateQrToken(deviceId));
    }

    @PostMapping("/{deviceId}/broker-sync/retry")
    public ApiResponse<Void> retryBrokerSync(@PathVariable UUID deviceId) {
        deviceRegistryService.retryBrokerSync(deviceId);
        return ApiResponse.success("Broker sync retry queued");
    }

    @PostMapping("/{deviceId}/revoke")
    public ApiResponse<Void> revokeDevice(@PathVariable UUID deviceId) {
        deviceRegistryService.revokeDevice(deviceId);
        return ApiResponse.success("Device revoked");
    }
}
