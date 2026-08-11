package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.OpsDto.*;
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

    private final TrackingAlertRepository trackingAlertRepository;
    private final ApplicationEventPublisher eventPublisher;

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

        return trackingAlertRepository.save(alert);
    }

    @Transactional
    public TrackingAlert raiseSos(UUID operationPlanId, UUID assignmentId, String message, UUID actorAccountId) {
        String dedupeKey = "SOS:" + (assignmentId != null ? assignmentId : operationPlanId);
        return trackingAlertRepository.findByOperationPlanIdAndDedupeKeyAndStatus(operationPlanId, dedupeKey, "OPEN")
                .map(existing -> {
                    existing.setLastOccurredAt(Instant.now());
                    existing.setMessage(message != null ? message : existing.getMessage());
                    return trackingAlertRepository.save(existing);
                })
                .orElseGet(() -> {
                    TrackingAlert alert = trackingAlertRepository.save(TrackingAlert.builder()
                        .operationPlanId(operationPlanId)
                        .assignmentId(assignmentId)
                        .alertType("SOS")
                        .severity("CRITICAL")
                        .status("OPEN")
                        .dedupeKey(dedupeKey)
                        .title("Tín hiệu SOS khẩn cấp")
                        .message(message != null ? message : "Nhân viên hiện trường đã gửi SOS thủ công.")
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
