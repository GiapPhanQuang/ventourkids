package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.entity.TrackingAlertSeverity;
import com.ventourkids.features.tracking.entity.TrackingAlertStatus;
import com.ventourkids.features.tracking.entity.TrackingAlertType;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TrackingAlertService {
    private static final List<TrackingAlertStatus> ACTIVE = List.of(
            TrackingAlertStatus.OPEN, TrackingAlertStatus.ACKNOWLEDGED);
    private final TrackingAlertRepository repository;
    private final TrackingRealtimeEventPublisher realtimePublisher;
    private final ObjectMapper objectMapper;
    private final TrackingNotificationService notificationService;

    public TrackingAlertService(
            TrackingAlertRepository repository,
            TrackingRealtimeEventPublisher realtimePublisher,
            ObjectMapper objectMapper,
            TrackingNotificationService notificationService) {
        this.repository = repository;
        this.realtimePublisher = realtimePublisher;
        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
    }

    @Transactional
    public TrackingAlert openOrUpdate(
            UUID operationPlanId,
            UUID assignmentId,
            UUID deviceId,
            TrackingAlertType type,
            TrackingAlertSeverity severity,
            String title,
            String message,
            Map<String, ?> evidence,
            Instant occurredAt) {
        String dedupeKey = type.name() + ":" + (assignmentId != null ? assignmentId : deviceId);
        TrackingAlert alert = repository.findByDedupeKeyAndStatusIn(dedupeKey, ACTIVE)
                .orElseGet(TrackingAlert::new);
        boolean created = alert.getId() == null;
        alert.setOperationPlanId(operationPlanId);
        alert.setAssignmentId(assignmentId);
        alert.setDeviceId(deviceId);
        alert.setAlertType(type);
        alert.setSeverity(severity);
        alert.setDedupeKey(dedupeKey);
        alert.setTitle(title);
        alert.setMessage(message);
        alert.setEvidence(json(evidence));
        alert.setLastOccurredAt(occurredAt);
        if (created) {
            alert.setStatus(TrackingAlertStatus.OPEN);
            alert.setFirstOccurredAt(occurredAt);
            alert.setNextEscalationAt(severity == TrackingAlertSeverity.INFO
                    ? null
                    : occurredAt.plus(type == TrackingAlertType.SOS
                            || severity == TrackingAlertSeverity.CRITICAL
                            ? Duration.ofMinutes(3) : Duration.ofMinutes(5)));
        }
        TrackingAlert saved = repository.save(alert);
        if (created) {
            notificationService.scheduleInitial(saved);
        }
        realtimePublisher.publish(operationPlanId, "alert.updated", AlertView.from(saved));
        return saved;
    }

    @Transactional
    public void resolveByDedupe(TrackingAlertType type, UUID assignmentId, UUID deviceId, String note) {
        String key = type.name() + ":" + (assignmentId != null ? assignmentId : deviceId);
        repository.findByDedupeKeyAndStatusIn(key, ACTIVE).ifPresent(alert -> {
            alert.setStatus(TrackingAlertStatus.RESOLVED);
            alert.setResolvedAt(Instant.now());
            alert.setResolutionNote(note);
            alert.setNextEscalationAt(null);
            repository.save(alert);
            realtimePublisher.publish(alert.getOperationPlanId(), "alert.updated", AlertView.from(alert));
        });
    }

    @Transactional
    public TrackingAlert acknowledge(UUID alertId, UUID actorAccountId) {
        TrackingAlert alert = find(alertId);
        if (alert.getStatus() == TrackingAlertStatus.RESOLVED
                || alert.getStatus() == TrackingAlertStatus.SUPPRESSED) {
            return alert;
        }
        alert.setStatus(TrackingAlertStatus.ACKNOWLEDGED);
        alert.setAcknowledgedByAccountId(actorAccountId);
        alert.setAcknowledgedAt(Instant.now());
        TrackingAlert saved = repository.save(alert);
        realtimePublisher.publish(alert.getOperationPlanId(), "alert.updated", AlertView.from(saved));
        return saved;
    }

    @Transactional
    public TrackingAlert resolve(UUID alertId, UUID actorAccountId, String note) {
        TrackingAlert alert = find(alertId);
        alert.setStatus(TrackingAlertStatus.RESOLVED);
        alert.setResolvedByAccountId(actorAccountId);
        alert.setResolvedAt(Instant.now());
        alert.setResolutionNote(note);
        alert.setNextEscalationAt(null);
        TrackingAlert saved = repository.save(alert);
        realtimePublisher.publish(alert.getOperationPlanId(), "alert.updated", AlertView.from(saved));
        return saved;
    }

    private TrackingAlert find(UUID alertId) {
        return repository.findById(alertId).orElseThrow(() -> new AppException(
                "TRK_ALERT_NOT_FOUND", "Tracking alert was not found", HttpStatus.NOT_FOUND));
    }

    private String json(Map<String, ?> evidence) {
        try {
            return objectMapper.writeValueAsString(evidence == null ? Map.of() : evidence);
        } catch (Exception exception) {
            return "{}";
        }
    }

    public record AlertView(
            UUID id,
            UUID operationPlanId,
            UUID assignmentId,
            TrackingAlertType type,
            TrackingAlertSeverity severity,
            TrackingAlertStatus status,
            String title,
            String message,
            Instant firstOccurredAt,
            Instant lastOccurredAt,
            int escalationLevel) {
        public static AlertView from(TrackingAlert alert) {
            return new AlertView(alert.getId(), alert.getOperationPlanId(), alert.getAssignmentId(),
                    alert.getAlertType(), alert.getSeverity(), alert.getStatus(), alert.getTitle(),
                    alert.getMessage(), alert.getFirstOccurredAt(), alert.getLastOccurredAt(),
                    alert.getEscalationLevel());
        }
    }
}
