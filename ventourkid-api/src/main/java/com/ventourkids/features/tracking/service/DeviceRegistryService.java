package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.DeviceCredentialRotationRequest;
import com.ventourkids.features.tracking.dto.DeviceRegistrationRequest;
import com.ventourkids.features.tracking.dto.GpsDeviceDto;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeviceRegistryService {
    private final GpsDeviceRepository gpsDeviceRepository;
    private final TrackingAuditService trackingAuditService;

    public DeviceRegistryService(
            GpsDeviceRepository gpsDeviceRepository,
            TrackingAuditService trackingAuditService) {
        this.gpsDeviceRepository = gpsDeviceRepository;
        this.trackingAuditService = trackingAuditService;
    }

    @Transactional
    public GpsDeviceDto register(DeviceRegistrationRequest request) {
        gpsDeviceRepository.findByDeviceCode(request.deviceCode())
                .ifPresent(existing -> {
                    throw new AppException(
                            TrackingErrorCodes.DEVICE_ALREADY_REGISTERED,
                            "GPS device is already registered",
                            HttpStatus.CONFLICT);
                });

        GpsDevice device = new GpsDevice();
        device.setDeviceCode(request.deviceCode());
        device.setCredentialRef(request.credentialRef());
        device.setCredentialStatus(DeviceCredentialStatus.ACTIVE);
        device.setTrackerState(TrackerState.UNASSIGNED);
        GpsDevice saved = gpsDeviceRepository.save(device);
        trackingAuditService.record(null, null, "GPS_DEVICE_REGISTERED", saved.getId(), null, "ALLOWED");
        return GpsDeviceDto.from(saved);
    }

    @Transactional(readOnly = true)
    public GpsDeviceDto getByDeviceCode(String deviceCode) {
        return GpsDeviceDto.from(findDevice(deviceCode));
    }

    @Transactional
    public GpsDeviceDto rotateCredential(String deviceCode, DeviceCredentialRotationRequest request) {
        GpsDevice device = findDevice(deviceCode);
        device.setCredentialRef(request.credentialRef());
        device.setCredentialStatus(DeviceCredentialStatus.ACTIVE);
        GpsDevice saved = gpsDeviceRepository.save(device);
        trackingAuditService.record(null, null, "GPS_DEVICE_CREDENTIAL_ROTATED", saved.getId(), null, "ALLOWED");
        return GpsDeviceDto.from(saved);
    }

    private GpsDevice findDevice(String deviceCode) {
        return gpsDeviceRepository.findByDeviceCode(deviceCode)
                .orElseThrow(() -> new AppException(
                        TrackingErrorCodes.DEVICE_NOT_FOUND,
                        "GPS device was not found",
                        HttpStatus.NOT_FOUND));
    }
}
