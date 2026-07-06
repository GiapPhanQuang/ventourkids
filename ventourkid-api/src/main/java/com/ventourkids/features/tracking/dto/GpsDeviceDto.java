package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerState;

import java.time.Instant;
import java.util.UUID;

public record GpsDeviceDto(
        UUID id,
        String deviceCode,
        String credentialRef,
        DeviceCredentialStatus credentialStatus,
        TrackerState trackerState,
        Instant lastSeenAt,
        Instant lastAuthenticatedAt) {

    public static GpsDeviceDto from(GpsDevice device) {
        return new GpsDeviceDto(
                device.getId(),
                device.getDeviceCode(),
                device.getCredentialRef(),
                device.getCredentialStatus(),
                device.getTrackerState(),
                device.getLastSeenAt(),
                device.getLastAuthenticatedAt());
    }
}
