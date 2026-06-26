package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class QrDeviceValidationService {
    private final GpsDeviceRepository gpsDeviceRepository;

    public QrDeviceValidationService(GpsDeviceRepository gpsDeviceRepository) {
        this.gpsDeviceRepository = gpsDeviceRepository;
    }

    public GpsDevice validateActiveDeviceCode(String deviceCode) {
        return gpsDeviceRepository.findByDeviceCode(deviceCode)
                .filter(device -> device.getCredentialStatus() == DeviceCredentialStatus.ACTIVE)
                .orElseThrow(() -> new AppException(
                        TrackingErrorCodes.QR_DEVICE_CODE_INVALID,
                        "QR device code is invalid",
                        HttpStatus.BAD_REQUEST));
    }
}
