package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.entity.DeviceProvisioningStatus;

import java.time.Instant;
import java.util.UUID;

public record GpsDeviceDto(
        UUID id,
        String deviceCode,
        String credentialRef,
        DeviceCredentialStatus credentialStatus,
        TrackerState trackerState,
        Instant lastSeenAt,
        Instant lastAuthenticatedAt,
        Instant lastMessageReceivedAt,
        Instant lastPositionRecordedAt,
        Integer batteryLevel,
        Integer signalQuality,
        DeviceProvisioningStatus provisioningStatus,
        String brokerSyncError) {

    public static GpsDeviceDto from(GpsDevice device) {
        return new GpsDeviceDto(
                device.getId(),
                device.getDeviceCode(),
                device.getCredentialRef(),
                device.getCredentialStatus(),
                device.getTrackerState(),
                device.getLastSeenAt(),
                device.getLastAuthenticatedAt(),
                device.getLastMessageReceivedAt(),
                device.getLastPositionRecordedAt(),
                device.getBatteryLevel(),
                device.getSignalQuality(),
                device.getProvisioningStatus(),
                device.getBrokerSyncError());
    }
}
