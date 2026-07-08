package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class DeviceCredentialService {
    private final GpsDeviceCredentialRepository gpsDeviceCredentialRepository;
    private final DeviceCredentialCryptoService credentialCryptoService;

    public DeviceCredentialService(GpsDeviceCredentialRepository gpsDeviceCredentialRepository,
                                   DeviceCredentialCryptoService credentialCryptoService) {
        this.gpsDeviceCredentialRepository = gpsDeviceCredentialRepository;
        this.credentialCryptoService = credentialCryptoService;
    }

    public String resolveActiveCredential(GpsDevice device) {
        if (device == null
                || device.getCredentialStatus() != DeviceCredentialStatus.ACTIVE
                || device.getCredentialRef() == null
                || device.getCredentialRef().isBlank()) {
            throw invalidCredential();
        }
        GpsDeviceCredential credential = gpsDeviceCredentialRepository
                .findByCredentialRefAndStatus(device.getCredentialRef(), DeviceCredentialStatus.ACTIVE)
                .orElseThrow(this::invalidCredential);
        if (device.getId() != null
                && credential.getDevice() != null
                && credential.getDevice().getId() != null
                && !device.getId().equals(credential.getDevice().getId())) {
            throw invalidCredential();
        }
        try {
            return credentialCryptoService.decrypt(credential.getEncryptedSecret());
        } catch (IllegalStateException exception) {
            throw invalidCredential();
        }
    }

    private AppException invalidCredential() {
        return new AppException(
                TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL,
                "Device credential is invalid",
                HttpStatus.UNAUTHORIZED);
    }
}
