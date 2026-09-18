package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.OpsDto.AcknowledgeAlertRequest;
import com.ventourkids.features.tracking.dto.OpsDto.ResolveAlertRequest;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.event.TrackingAlertRaisedEvent;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TrackingAlertService {

    public static final String TYPE_LOW_BATTERY = "LOW_BATTERY";
    public static final String TYPE_GPS_SIGNAL_LOST = "GPS_SIGNAL_LOST";
    public static final String TYPE_GPS_GAP_OVERRIDE = "GPS_GAP_OVERRIDE";
    public static final String TYPE_GEOFENCE_ENTER = "GEOFENCE_ENTER";
    public static final String TYPE_GEOFENCE_EXIT = "GEOFENCE_EXIT";

    static final Duration GPS_LOST_NOTIFY_COOLDOWN = Duration.ofMinutes(15);

    private static final List<String> ACTIVE_STATUSES = List.of("OPEN", "ACKNOWLEDGED");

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
        String dedupeKey = dedupeKey(operationPlanId, tourGuideId, type);
        Optional<TrackingAlert> existing = findActiveAlert(operationPlanId, tourGuideId, type);
        if (existing.isPresent()) {
            TrackingAlert saved = refreshAlert(existing.get(), severity, title, message, now);
            trackingSseService.publishEvent(operationPlanId, "alert.updated", saved);
            return saved;
        }
        if (TYPE_GPS_SIGNAL_LOST.equals(type)) {
            Optional<TrackingAlert> recent = trackingAlertRepository
                    .findFirstByOperationPlanIdAndDedupeKeyOrderByLastOccurredAtDesc(operationPlanId, dedupeKey)
                    .filter(alert -> recentlyResolved(alert, now));
            if (recent.isPresent()) {
                TrackingAlert saved = reopenQuietly(recent.get(), severity, title, message, now);
                trackingSseService.publishEvent(operationPlanId, "alert.updated", saved);
                return saved;
            }
        }
        try {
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
            trackingSseService.publishEvent(operationPlanId, "alert.updated", created);
            return created;
        } catch (DataIntegrityViolationException conflict) {
            TrackingAlert saved = findActiveAlert(operationPlanId, tourGuideId, type)
                    .map(alert -> refreshAlert(alert, severity, title, message, now))
                    .orElseThrow(() -> conflict);
            trackingSseService.publishEvent(operationPlanId, "alert.updated", saved);
            return saved;
        }
    }

    public boolean hasActive(UUID operationPlanId, UUID tourGuideId, String type) {
        if (operationPlanId == null || type == null) {
            return false;
        }
        return findActiveAlert(operationPlanId, tourGuideId, type).isPresent();
    }

    @Transactional
    public void resolveOpenByPlan(UUID operationPlanId, String type, String note) {
        if (operationPlanId == null || type == null) {
            return;
        }
        for (TrackingAlert alert : trackingAlertRepository.findByOperationPlanId(operationPlanId)) {
            if (!type.equals(alert.getAlertType()) || !ACTIVE_STATUSES.contains(alert.getStatus())) {
                continue;
            }
            alert.setStatus("RESOLVED");
            alert.setResolvedAt(Instant.now());
            alert.setResolutionNote(note);
            TrackingAlert saved = trackingAlertRepository.save(alert);
            trackingSseService.publishEvent(operationPlanId, "alert.updated", saved);
        }
    }

    @Transactional
    public void resolveOpen(UUID operationPlanId, UUID tourGuideId, String type, String note) {
        if (operationPlanId == null || type == null) {
            return;
        }
        findActiveAlert(operationPlanId, tourGuideId, type).ifPresent(alert -> {
            alert.setStatus("RESOLVED");
            alert.setResolvedAt(Instant.now());
            alert.setResolutionNote(note);
            TrackingAlert saved = trackingAlertRepository.save(alert);
            trackingSseService.publishEvent(operationPlanId, "alert.updated", saved);
        });
    }

    static String dedupeKey(UUID operationPlanId, UUID tourGuideId, String type) {
        return type + ":" + operationPlanId + ":" + (tourGuideId != null ? tourGuideId : "plan");
    }

    /** Legacy rows used type:guideId before plan was part of the dedupe key. */
    static String legacyDedupeKey(UUID tourGuideId, String type) {
        return type + ":" + (tourGuideId != null ? tourGuideId : "plan");
    }

    private Optional<TrackingAlert> findActiveAlert(UUID operationPlanId, UUID tourGuideId, String type) {
        String dedupeKey = dedupeKey(operationPlanId, tourGuideId, type);
        Optional<TrackingAlert> byPlan = trackingAlertRepository
                .findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(operationPlanId, dedupeKey, ACTIVE_STATUSES);
        if (byPlan.isPresent()) {
            return byPlan;
        }
        String legacyKey = legacyDedupeKey(tourGuideId, type);
        Optional<TrackingAlert> legacyOnPlan = trackingAlertRepository
                .findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(operationPlanId, legacyKey, ACTIVE_STATUSES);
        if (legacyOnPlan.isPresent()) {
            return legacyOnPlan;
        }
        return trackingAlertRepository.findFirstByDedupeKeyAndStatusIn(legacyKey, ACTIVE_STATUSES)
                .filter(alert -> operationPlanId.equals(alert.getOperationPlanId()));
    }

    private static boolean recentlyResolved(TrackingAlert alert, Instant now) {
        return "RESOLVED".equals(alert.getStatus())
                && alert.getResolvedAt() != null
                && !alert.getResolvedAt().isBefore(now.minus(GPS_LOST_NOTIFY_COOLDOWN));
    }

    private TrackingAlert reopenQuietly(
            TrackingAlert existing, String severity, String title, String message, Instant now) {
        existing.setStatus("OPEN");
        existing.setSeverity(severity);
        existing.setTitle(title);
        existing.setMessage(message);
        existing.setLastOccurredAt(now);
        existing.setResolvedAt(null);
        existing.setResolvedByAccountId(null);
        existing.setResolutionNote(null);
        return trackingAlertRepository.save(existing);
    }

    private TrackingAlert refreshAlert(
            TrackingAlert existing, String severity, String title, String message, Instant now) {
        existing.setLastOccurredAt(now);
        existing.setSeverity(severity);
        existing.setTitle(title);
        existing.setMessage(message);
        return trackingAlertRepository.save(existing);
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
