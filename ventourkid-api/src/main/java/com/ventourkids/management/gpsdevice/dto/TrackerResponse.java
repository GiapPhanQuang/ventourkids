package com.ventourkids.management.gpsdevice.dto;

import com.ventourkids.management.gpsdevice.entity.TrackerStatus;

import java.time.Instant;
import java.util.UUID;

public record TrackerResponse(
        UUID id,
        String deviceCode,
        TrackerStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
