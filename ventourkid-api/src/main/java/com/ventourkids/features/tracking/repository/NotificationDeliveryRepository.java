package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.NotificationDelivery;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, UUID> {
    boolean existsByTrackingAlertIdAndRecipientAccountIdAndChannel(
            UUID trackingAlertId, UUID recipientAccountId, String channel);
    List<NotificationDelivery> findTop100ByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAt(
            Collection<String> statuses, Instant nextAttemptAt);
}
