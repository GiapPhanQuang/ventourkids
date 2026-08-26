package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.event.TrackingAlertRaisedEvent;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TelemetrySyncProcessor {

    private final TrackingAlertRepository trackingAlertRepository;
    private final TrackingSseService trackingSseService;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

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

            if (event.getBatteryLevel() != null && event.getBatteryLevel() < 15) {
                TrackingAlert alert = createOrUpdateAlert(event.getOperationPlanId(), event.getTourGuideId(),
                        "LOW_BATTERY", "WARNING", "Pin sắp cạn",
                        "Mức pin điện thoại hướng dẫn viên còn " + event.getBatteryLevel() + "%.");
                if (alert != null) {
                    trackingSseService.publishEvent(event.getOperationPlanId(), "alert.updated", alert);
                }
            }

            trackingSseService.publishEvent(event.getOperationPlanId(), "location.updated", lastLoc);

        } catch (Exception e) {
            log.error("Error processing telemetry for guide {}", event.getTourGuideId(), e);
        }
    }

    private TrackingAlert createOrUpdateAlert(
            UUID planId, UUID tourGuideId, String type, String severity, String title, String msg) {
        if (planId == null) {
            return null;
        }
        String dedupeKey = type + ":" + tourGuideId;
        return trackingAlertRepository.findByOperationPlanIdAndDedupeKeyAndStatus(planId, dedupeKey, "OPEN")
                .map(existing -> {
                    existing.setLastOccurredAt(Instant.now());
                    existing.setSeverity(severity);
                    existing.setTitle(title);
                    existing.setMessage(msg);
                    return trackingAlertRepository.save(existing);
                })
                .orElseGet(() -> {
                    TrackingAlert alert = trackingAlertRepository.save(TrackingAlert.builder()
                        .operationPlanId(planId)
                        .tourGuideId(tourGuideId)
                        .alertType(type)
                        .severity(severity)
                        .status("OPEN")
                        .dedupeKey(dedupeKey)
                        .title(title)
                        .message(msg)
                        .firstOccurredAt(Instant.now())
                        .lastOccurredAt(Instant.now())
                        .build());
                    publishRaised(alert);
                    return alert;
                });
    }

    private void publishRaised(TrackingAlert alert) {
        eventPublisher.publishEvent(new TrackingAlertRaisedEvent(
                alert.getId(),
                alert.getOperationPlanId(),
                alert.getAlertType(),
                alert.getSeverity(),
                alert.getTitle(),
                alert.getMessage(),
                Instant.now()));
    }
}
