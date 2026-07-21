package com.ventourkids.features.tracking.controller;

import com.ventourkids.features.tracking.dto.DeviceDto.*;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.service.DeviceQrCodeService;
import com.ventourkids.features.tracking.service.DeviceRegistryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking/devices")
@RequiredArgsConstructor
public class TrackingDeviceAdminController {

    private final DeviceRegistryService deviceRegistryService;
    private final DeviceQrCodeService deviceQrCodeService;

    @PostMapping("/register")
    public ResponseEntity<DeviceCredentialResponse> registerDevice(@RequestBody RegisterDeviceRequest request) {
        return ResponseEntity.ok(deviceRegistryService.registerDevice(request));
    }

    @GetMapping
    public ResponseEntity<List<GpsDevice>> getAllDevices() {
        return ResponseEntity.ok(deviceRegistryService.getAllDevices());
    }

    @GetMapping("/{deviceId}/qr")
    public ResponseEntity<String> getDeviceQrToken(@PathVariable UUID deviceId) {
        return ResponseEntity.ok(deviceQrCodeService.generateQrToken(deviceId));
    }
}
