package com.ventourkids.features.notification.dto;

import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record CreateDemoNotificationRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 4000) String body,
        NotificationPriority priority,
        NotificationCategory category,
        @Size(max = 500) String actionPath,
        List<UUID> accountIds
) {
}
