package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class DeviceCredentialService {
    private final Map<String, String> credentialStore;

    public DeviceCredentialService(
            @Value("#{${tracking.device-credentials:{}}}") Map<String, String> credentialStore) {
        this.credentialStore = credentialStore == null ? Map.of() : Map.copyOf(credentialStore);
    }

    public String resolveActiveCredential(GpsDevice device) {
        if (device.getCredentialStatus() != DeviceCredentialStatus.ACTIVE) {
            throw invalidCredential();
        }
        String credential = credentialStore.get(device.getCredentialRef());
        if (credential == null || credential.isBlank()) {
            throw invalidCredential();
        }
        return credential;
    }

    private AppException invalidCredential() {
        return new AppException(
                TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL,
                "Device credential is invalid",
                HttpStatus.UNAUTHORIZED);
    }
}
