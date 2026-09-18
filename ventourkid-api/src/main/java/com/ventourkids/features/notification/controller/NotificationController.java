package com.ventourkids.features.notification.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.notification.dto.CreateDemoNotificationRequest;
import com.ventourkids.features.notification.dto.NotificationFilter;
import com.ventourkids.features.notification.dto.NotificationPageResponse;
import com.ventourkids.features.notification.dto.NotificationResponse;
import com.ventourkids.features.notification.dto.RegisterDeviceTokenRequest;
import com.ventourkids.features.notification.dto.UnreadCountResponse;
import com.ventourkids.features.notification.service.DeviceTokenService;
import com.ventourkids.features.notification.service.NotificationRealtimePublisher;
import com.ventourkids.features.notification.service.NotificationService;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationRealtimePublisher realtimePublisher;
    private final DeviceTokenService deviceTokenService;

    public NotificationController(NotificationService notificationService,
                                  NotificationRealtimePublisher realtimePublisher,
                                  DeviceTokenService deviceTokenService) {
        this.notificationService = notificationService;
        this.realtimePublisher = realtimePublisher;
        this.deviceTokenService = deviceTokenService;
    }

    @GetMapping
    public ApiResponse<NotificationPageResponse> list(
            Authentication authentication,
            @RequestParam(defaultValue = "ALL") NotificationFilter filter,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success("Notifications loaded",
                notificationService.listInbox(accountId(authentication), filter, page, size));
    }

    @GetMapping("/unread-count")
    public ApiResponse<UnreadCountResponse> unreadCount(Authentication authentication) {
        return ApiResponse.success("Unread count loaded",
                notificationService.unreadCount(accountId(authentication)));
    }

    /**
     * Long-lived SSE stream for badge + inbox push (cookie/JWT auth via Spring Security).
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(Authentication authentication, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Connection", "keep-alive");
        try {
            response.setBufferSize(512);
        } catch (IllegalStateException ignored) {
            // Response already committed — stream headers still apply.
        }
        UUID accountId = accountId(authentication);
        long unread = notificationService.unreadCount(accountId).unreadCount();
        return realtimePublisher.subscribe(accountId, unread);
    }

    @PatchMapping("/{recipientId}/read")
    public ApiResponse<NotificationResponse> markRead(@PathVariable UUID recipientId,
                                                      Authentication authentication) {
        return ApiResponse.success("Notification marked as read",
                notificationService.markRead(accountId(authentication), recipientId));
    }

    @PatchMapping("/read-all")
    public ApiResponse<Map<String, Long>> markAllRead(Authentication authentication) {
        long updated = notificationService.markAllRead(accountId(authentication));
        return ApiResponse.success("All notifications marked as read", Map.of("updatedCount", updated));
    }

    @PostMapping("/demo")
    public ApiResponse<NotificationResponse> createDemo(@Valid @RequestBody CreateDemoNotificationRequest request,
                                                        Authentication authentication) {
        return ApiResponse.success("Demo notification created",
                notificationService.createDemo(accountId(authentication), authentication, request));
    }

    @PostMapping("/device-tokens")
    public ApiResponse<Map<String, Object>> registerDeviceToken(
            Authentication authentication,
            @Valid @RequestBody RegisterDeviceTokenRequest request) {
        var saved = deviceTokenService.register(accountId(authentication), request);
        return ApiResponse.success("Device token registered", Map.of(
                "id", saved.getId(),
                "platform", saved.getPlatform()));
    }

    @DeleteMapping("/device-tokens")
    public ApiResponse<Map<String, Object>> unregisterDeviceToken(
            Authentication authentication,
            @RequestParam String token) {
        deviceTokenService.unregister(accountId(authentication), token);
        return ApiResponse.success("Device token removed", Map.of("removed", true));
    }

    private UUID accountId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
