package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.PreciseTelemetryDto;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PreciseTelemetryAccessService {
    private final TelemetryEventRepository telemetryEventRepository;
    private final TrackingVisibilityService trackingVisibilityService;
    private final TrackingAuditPersistenceService trackingAuditPersistenceService;

    public PreciseTelemetryAccessService(
            TelemetryEventRepository telemetryEventRepository,
            TrackingVisibilityService trackingVisibilityService,
            TrackingAuditPersistenceService trackingAuditPersistenceService) {
        this.telemetryEventRepository = telemetryEventRepository;
        this.trackingVisibilityService = trackingVisibilityService;
        this.trackingAuditPersistenceService = trackingAuditPersistenceService;
    }

    public List<PreciseTelemetryDto> latestPreciseTelemetry(boolean allowed, String reason, String role) {
        try {
            trackingVisibilityService.assertPreciseTelemetryAllowed(allowed, reason != null && !reason.isBlank());
        } catch (RuntimeException exception) {
            trackingAuditPersistenceService.record(null, role, null, null, null, null, TrackingAuditAction.VIEW_RAW_TELEMETRY, reason, "DENIED", null);
            throw exception;
        }
        trackingAuditPersistenceService.record(null, role, null, null, null, null, TrackingAuditAction.VIEW_RAW_TELEMETRY, reason, "ALLOWED", null);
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
