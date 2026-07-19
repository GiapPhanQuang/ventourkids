package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.NotificationDelivery;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.entity.TrackingAlertSeverity;
import com.ventourkids.features.tracking.entity.TrackingAlertStatus;
import com.ventourkids.features.tracking.entity.TrackingAlertType;
import com.ventourkids.features.tracking.repository.NotificationDeliveryRepository;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class TrackingNotificationService {
    private static final List<TrackingAlertStatus> ESCALATABLE = List.of(TrackingAlertStatus.OPEN);
    private final NotificationDeliveryRepository deliveryRepository;
    private final TrackingAlertRepository alertRepository;
    private final TrackingOperationAccessRepository accessRepository;
    private final KafkaEventPublisher kafkaPublisher;

    public TrackingNotificationService(
            NotificationDeliveryRepository deliveryRepository,
            TrackingAlertRepository alertRepository,
            TrackingOperationAccessRepository accessRepository,
            KafkaEventPublisher kafkaPublisher) {
        this.deliveryRepository = deliveryRepository;
        this.alertRepository = alertRepository;
        this.accessRepository = accessRepository;
        this.kafkaPublisher = kafkaPublisher;
    }

    @Transactional
    public void scheduleInitial(TrackingAlert alert) {
        Set<UUID> recipients = new LinkedHashSet<>();
        if (alert.getAlertType() == TrackingAlertType.SOS) {
            recipients.addAll(accessRepository.activeStaffAccounts(alert.getOperationPlanId(), "TOUR_GUIDE"));
            recipients.addAll(accessRepository.activeStaffAccounts(alert.getOperationPlanId(), "TOUR_MANAGER"));
        } else if (alert.getSeverity() == TrackingAlertSeverity.INFO) {
            recipients.addAll(accessRepository.activeStaffAccounts(alert.getOperationPlanId(), "TOUR_GUIDE"));
            recipients.addAll(accessRepository.activeStaffAccounts(alert.getOperationPlanId(), "TOUR_MANAGER"));
            recipients.addAll(accessRepository.schoolRepresentativeAccounts(alert.getOperationPlanId()));
            recipients.addAll(accessRepository.parentAccountsForAssignment(
                    alert.getOperationPlanId(), alert.getAssignmentId()));
            if (alert.getAlertType() == TrackingAlertType.DEVICE_REPLACED) {
                recipients.addAll(accessRepository.activeStaffAccounts(
                        alert.getOperationPlanId(), "TOUR_OPERATOR_STAFF"));
            }
        } else {
            recipients.addAll(accessRepository.activeStaffAccounts(alert.getOperationPlanId(), "TOUR_GUIDE"));
        }
        createDeliveries(alert, recipients, false);
    }

    @Scheduled(fixedDelay = 30_000L)
    @Transactional
    public void escalateDueAlerts() {
        Instant now = Instant.now();
        for (TrackingAlert alert : alertRepository
                .findByStatusInAndNextEscalationAtLessThanEqual(ESCALATABLE, now)) {
            Set<UUID> recipients;
            if (alert.getEscalationLevel() == 0) {
                recipients = accessRepository.activeStaffAccounts(alert.getOperationPlanId(), "TOUR_MANAGER");
                alert.setEscalationLevel(1);
                alert.setNextEscalationAt(now.plus(Duration.ofMinutes(5)));
            } else if (alert.getEscalationLevel() == 1) {
                recipients = accessRepository.schoolRepresentativeAccounts(alert.getOperationPlanId());
                alert.setEscalationLevel(2);
                alert.setNextEscalationAt(null);
            } else {
                alert.setNextEscalationAt(null);
                recipients = Set.of();
            }
            createDeliveries(alert, recipients,
                    alert.getAlertType() == TrackingAlertType.SOS
                            || alert.getSeverity() == TrackingAlertSeverity.CRITICAL);
            alertRepository.save(alert);
        }
    }

    @Scheduled(fixedDelay = 15_000L)
    @Transactional
    public void dispatchPending() {
        Instant now = Instant.now();
        List<NotificationDelivery> deliveries = deliveryRepository
                .findTop100ByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAt(
                        List.of("PENDING", "RETRY"), now);
        for (NotificationDelivery delivery : deliveries) {
            try {
                kafkaPublisher.publishNotificationEventAndWait("TRACKING_ALERT_DELIVERY_REQUESTED", Map.of(
                        "deliveryId", delivery.getId(),
                        "trackingAlertId", delivery.getTrackingAlertId(),
                        "recipientAccountId", delivery.getRecipientAccountId(),
                        "channel", delivery.getChannel()));
                delivery.setAttemptCount(delivery.getAttemptCount() + 1);
                delivery.setStatus("QUEUED");
                delivery.setSentAt(now);
                delivery.setLastError(null);
            } catch (RuntimeException exception) {
                int attempts = delivery.getAttemptCount() + 1;
                delivery.setAttemptCount(attempts);
                delivery.setLastError(limit(exception.getMessage()));
                if (attempts >= 4) {
                    delivery.setStatus("FAILED");
                } else {
                    delivery.setStatus("RETRY");
                    Duration retryDelay = attempts == 1
                            ? Duration.ofMinutes(1)
                            : attempts == 2 ? Duration.ofMinutes(5) : Duration.ofMinutes(15);
                    delivery.setNextAttemptAt(now.plus(retryDelay));
                }
            }
            deliveryRepository.save(delivery);
        }
    }

    private void createDeliveries(TrackingAlert alert, Set<UUID> recipients, boolean includeSms) {
        List<String> channels = new ArrayList<>(List.of("IN_APP", "PUSH"));
        if (alert.getSeverity() != TrackingAlertSeverity.INFO) {
            channels.add("EMAIL");
        }
        if (includeSms) {
            channels.add("SMS");
        }
        for (UUID recipient : recipients) {
            for (String channel : channels) {
                if (deliveryRepository.existsByTrackingAlertIdAndRecipientAccountIdAndChannel(
                        alert.getId(), recipient, channel)) {
                    continue;
                }
                NotificationDelivery delivery = new NotificationDelivery();
                delivery.setTrackingAlertId(alert.getId());
                delivery.setRecipientAccountId(recipient);
                delivery.setChannel(channel);
                if ("IN_APP".equals(channel)) {
                    delivery.setStatus("SENT");
                    delivery.setSentAt(Instant.now());
                }
                deliveryRepository.save(delivery);
            }
        }
    }

    private String limit(String value) {
        if (value == null) return "Notification dispatch failed";
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }
}
