package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.OpsDto.AcknowledgeAlertRequest;
import com.ventourkids.features.tracking.dto.OpsDto.ResolveAlertRequest;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.event.TrackingAlertRaisedEvent;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TrackingAlertService {

    public static final String TYPE_LOW_BATTERY = "LOW_BATTERY";
    public static final String TYPE_GPS_SIGNAL_LOST = "GPS_SIGNAL_LOST";
    public static final String TYPE_GPS_GAP_OVERRIDE = "GPS_GAP_OVERRIDE";

    private final TrackingAlertRepository trackingAlertRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final TrackingSseService trackingSseService;

    public List<TrackingAlert> getAlertsByPlan(UUID operationPlanId, String status) {
        if (status != null && !status.isEmpty()) {
            return trackingAlertRepository.findByOperationPlanIdAndStatus(operationPlanId, status);
        }
        return trackingAlertRepository.findByOperationPlanId(operationPlanId);
    }

    @Transactional
    public TrackingAlert acknowledgeAlert(AcknowledgeAlertRequest request, UUID actorAccountId) {
        TrackingAlert alert = trackingAlertRepository.findById(request.getAlertId())
                .orElseThrow(() -> new IllegalArgumentException("Alert not found: " + request.getAlertId()));

        alert.setStatus("ACKNOWLEDGED");
        alert.setAcknowledgedByAccountId(actorAccountId);
        alert.setAcknowledgedAt(Instant.now());
        if (request.getNote() != null) {
            alert.setResolutionNote(request.getNote());
        }

        return trackingAlertRepository.save(alert);
    }

    @Transactional
    public TrackingAlert resolveAlert(ResolveAlertRequest request, UUID actorAccountId) {
        TrackingAlert alert = trackingAlertRepository.findById(request.getAlertId())
                .orElseThrow(() -> new IllegalArgumentException("Alert not found: " + request.getAlertId()));

        alert.setStatus("RESOLVED");
        alert.setResolvedByAccountId(actorAccountId);
        alert.setResolvedAt(Instant.now());
        alert.setResolutionNote(request.getResolutionNote());

        TrackingAlert saved = trackingAlertRepository.save(alert);
        trackingSseService.publishEvent(saved.getOperationPlanId(), "alert.updated", saved);
        return saved;
    }

    @Transactional
    public TrackingAlert raiseOrRefresh(
            UUID operationPlanId,
            UUID tourGuideId,
            String type,
            String severity,
            String title,
            String message) {
        if (operationPlanId == null) {
            throw new IllegalArgumentException("operationPlanId is required");
        }
        Instant now = Instant.now();
        String dedupeKey = type + ":" + (tourGuideId != null ? tourGuideId : "plan");
        TrackingAlert saved = trackingAlertRepository
                .findByOperationPlanIdAndDedupeKeyAndStatus(operationPlanId, dedupeKey, "OPEN")
                .map(existing -> {
                    existing.setLastOccurredAt(now);
                    existing.setSeverity(severity);
                    existing.setTitle(title);
                    existing.setMessage(message);
                    return trackingAlertRepository.save(existing);
                })
                .orElseGet(() -> {
                    TrackingAlert created = trackingAlertRepository.save(TrackingAlert.builder()
                            .operationPlanId(operationPlanId)
                            .tourGuideId(tourGuideId)
                            .alertType(type)
                            .severity(severity)
                            .status("OPEN")
                            .dedupeKey(dedupeKey)
                            .title(title)
                            .message(message)
                            .firstOccurredAt(now)
                            .lastOccurredAt(now)
                            .build());
                    publishRaised(created);
                    return created;
                });
        trackingSseService.publishEvent(operationPlanId, "alert.updated", saved);
        return saved;
    }

    @Transactional
    public void resolveOpen(UUID operationPlanId, UUID tourGuideId, String type, String note) {
        if (operationPlanId == null || type == null) {
            return;
        }
        String dedupeKey = type + ":" + (tourGuideId != null ? tourGuideId : "plan");
        trackingAlertRepository
                .findByOperationPlanIdAndDedupeKeyAndStatus(operationPlanId, dedupeKey, "OPEN")
                .ifPresent(alert -> {
                    alert.setStatus("RESOLVED");
                    alert.setResolvedAt(Instant.now());
                    alert.setResolutionNote(note);
                    TrackingAlert saved = trackingAlertRepository.save(alert);
                    trackingSseService.publishEvent(operationPlanId, "alert.updated", saved);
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
