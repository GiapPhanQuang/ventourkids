package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class TelemetrySyncProcessor {

    private final TrackingAlertService trackingAlertService;
    private final TrackingSseService trackingSseService;
    private final GeofenceCheckpointService geofenceCheckpointService;
    private final ObjectMapper objectMapper;

    @Transactional
    public void processTelemetry(TelemetryEvent event) {
        if (event.getOperationPlanId() == null) {
            return;
        }

        try {
            ObjectNode lastLoc = objectMapper.createObjectNode();
            if (event.getTourGuideId() != null) {
                lastLoc.put("tourGuideId", event.getTourGuideId().toString());
            }
            if (event.getOperationVehicleId() != null) {
                lastLoc.put("operationVehicleId", event.getOperationVehicleId().toString());
            }
            lastLoc.put("latitude", event.getLatitude() != null ? event.getLatitude().doubleValue() : 0.0);
            lastLoc.put("longitude", event.getLongitude() != null ? event.getLongitude().doubleValue() : 0.0);
            lastLoc.put("headingDegrees", event.getHeadingDegrees() != null ? event.getHeadingDegrees().doubleValue() : 0.0);
            lastLoc.put("batteryLevel", event.getBatteryLevel() != null ? event.getBatteryLevel() : 100);
            lastLoc.put("recordedAt", event.getRecordedAt() != null ? event.getRecordedAt().toString() : Instant.now().toString());
            if (event.getAccuracyMeters() != null) {
                lastLoc.put("accuracyMeters", event.getAccuracyMeters().doubleValue());
            }
            lastLoc.put("qualityStatus", event.getQualityStatus());
            lastLoc.put("freshness", "LIVE");
            lastLoc.put("lastSeenAgeSeconds", 0);

            if (isFreshPosition(event)) {
                trackingAlertService.resolveOpen(
                        event.getOperationPlanId(),
                        event.getTourGuideId(),
                        TrackingAlertService.TYPE_GPS_SIGNAL_LOST,
                        "Tín hiệu GPS điện thoại HDV đã trở lại");
                geofenceCheckpointService.process(event);
            }

            if (event.getBatteryLevel() != null && event.getBatteryLevel() < 15) {
                trackingAlertService.raiseOrRefresh(
                        event.getOperationPlanId(),
                        event.getTourGuideId(),
                        TrackingAlertService.TYPE_LOW_BATTERY,
                        "WARNING",
                        "Pin sắp cạn",
                        "Mức pin điện thoại hướng dẫn viên còn " + event.getBatteryLevel() + "%.");
            }

            trackingSseService.publishEvent(event.getOperationPlanId(), "location.updated", lastLoc);

        } catch (Exception e) {
            log.error("Error processing telemetry for guide {}", event.getTourGuideId(), e);
        }
    }

    static boolean isFreshPosition(TelemetryEvent event) {
        if (!"POSITION".equals(event.getEventType())
                || event.getLatitude() == null
                || event.getLongitude() == null
                || event.getRecordedAt() == null) {
            return false;
        }
        Duration age = Duration.between(event.getRecordedAt(), Instant.now());
        return age.compareTo(GpsSignalWatchService.SIGNAL_WINDOW) <= 0;
    }
}
