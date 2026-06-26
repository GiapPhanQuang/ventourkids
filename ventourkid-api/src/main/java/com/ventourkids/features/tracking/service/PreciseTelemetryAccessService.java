package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.PreciseTelemetryDto;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PreciseTelemetryAccessService {
    private final TelemetryEventRepository telemetryEventRepository;
    private final TrackingVisibilityService trackingVisibilityService;
    private final TrackingAuditService trackingAuditService;

    public PreciseTelemetryAccessService(
            TelemetryEventRepository telemetryEventRepository,
            TrackingVisibilityService trackingVisibilityService,
            TrackingAuditService trackingAuditService) {
        this.telemetryEventRepository = telemetryEventRepository;
        this.trackingVisibilityService = trackingVisibilityService;
        this.trackingAuditService = trackingAuditService;
    }

    public List<PreciseTelemetryDto> latestPreciseTelemetry(boolean allowed, String reason, String role) {
        try {
            trackingVisibilityService.assertPreciseTelemetryAllowed(allowed, reason != null && !reason.isBlank());
        } catch (RuntimeException exception) {
            trackingAuditService.record(null, role, "RAW_TELEMETRY_ACCESS", null, reason, "DENIED");
            throw exception;
        }
        trackingAuditService.record(null, role, "RAW_TELEMETRY_ACCESS", null, reason, "ALLOWED");
        return telemetryEventRepository.findTop50ByOrderByRecordedAtDesc().stream()
                .map(event -> new PreciseTelemetryDto(
                        event.getId(),
                        event.getDevice().getId(),
                        event.getAssignmentId(),
                        event.getEventId(),
                        event.getSequenceNo(),
                        event.getLatitude(),
                        event.getLongitude(),
                        event.getBatteryLevel(),
                        event.getRecordedAt(),
                        event.getReceivedAt()))
                .toList();
    }
}
