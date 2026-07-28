package com.ventourkids.features.notification.dto;

import java.util.List;

public record NotificationPageResponse(
        List<NotificationResponse> items,
        long totalElements,
        int totalPages,
        int page,
        int size,
        long unreadCount) {
}
