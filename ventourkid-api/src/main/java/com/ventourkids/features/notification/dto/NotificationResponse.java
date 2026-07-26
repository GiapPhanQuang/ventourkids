package com.ventourkids.features.notification.dto;

import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record NotificationResponse(
        UUID recipientId,
        UUID notificationId,
        NotificationType type,
        NotificationPriority priority,
        NotificationCategory category,
        String title,
        String body,
        UUID referenceId,
        String referenceType,
        Map<String, Object> payload,
        String sourceEvent,
        boolean read,
        Instant readAt,
        Instant createdAt) {
}
