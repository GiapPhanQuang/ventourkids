package com.ventourkids.features.notification.service;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.Notification;
import com.ventourkids.features.notification.dto.NotificationResponse;
import com.ventourkids.features.notification.entity.DeviceToken;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Optional FCM delivery. When disabled or credentials missing, in-app + SSE still work.
 */
@Service
public class FcmPushService {

    private static final Logger log = LoggerFactory.getLogger(FcmPushService.class);

    private final DeviceTokenService deviceTokenService;
    private final boolean enabled;
    private final String credentialsPath;
    private volatile boolean ready;

    public FcmPushService(
            DeviceTokenService deviceTokenService,
            @Value("${notification.fcm.enabled:false}") boolean enabled,
            @Value("${notification.fcm.credentials-path:}") String credentialsPath) {
        this.deviceTokenService = deviceTokenService;
        this.enabled = enabled;
        this.credentialsPath = credentialsPath;
    }

    @PostConstruct
    void init() {
        if (!enabled) {
            log.info("[FCM] Disabled (notification.fcm.enabled=false)");
            return;
        }
        if (!StringUtils.hasText(credentialsPath) || !Files.isRegularFile(Path.of(credentialsPath))) {
            log.warn("[FCM] Enabled but credentials file missing at '{}'", credentialsPath);
            return;
        }
        try (InputStream stream = new FileInputStream(credentialsPath)) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(stream))
                    .build();
            if (FirebaseApp.getApps().isEmpty()) {
                FirebaseApp.initializeApp(options);
            }
            ready = true;
            log.info("[FCM] Initialized with credentials {}", credentialsPath);
        } catch (Exception exception) {
            log.error("[FCM] Failed to initialize Firebase Admin SDK", exception);
        }
    }

    public boolean isReady() {
        return enabled && ready;
    }

    public void pushToAccounts(Set<UUID> accountIds, NotificationResponse notification) {
        if (!enabled) {
            log.info("[FCM] Skip push — notification.fcm.enabled=false");
            return;
        }
        if (!ready) {
            log.warn("[FCM] Skip push — Firebase Admin not ready (check credentials path)");
            return;
        }
        if (accountIds == null || accountIds.isEmpty() || notification == null) {
            return;
        }
        List<DeviceToken> tokens = deviceTokenService.findTokensForAccounts(accountIds);
        if (tokens.isEmpty()) {
            log.info("[FCM] No device tokens for accounts {} (guide must stay logged-in on app)",
                    accountIds);
            return;
        }

        Map<String, String> data = toStringMap(notification.payload());
        data.put("type", notification.type() != null ? notification.type().name() : "SYSTEM");
        data.put("notificationId", notification.notificationId() != null
                ? notification.notificationId().toString() : "");
        data.put("recipientId", notification.recipientId() != null
                ? notification.recipientId().toString() : "");
        if (notification.referenceId() != null) {
            data.put("referenceId", notification.referenceId().toString());
        }
        if (StringUtils.hasText(notification.referenceType())) {
            data.put("referenceType", notification.referenceType());
        }

        log.info("[FCM] Pushing '{}' to {} token(s) for {} account(s)",
                notification.title(), tokens.size(), accountIds.size());
        for (DeviceToken deviceToken : tokens) {
            sendOne(deviceToken, notification.title(), notification.body(), data);
        }
    }

    private void sendOne(DeviceToken deviceToken, String title, String body, Map<String, String> data) {
        try {
            Message message = Message.builder()
                    .setToken(deviceToken.getToken())
                    .setNotification(Notification.builder()
                            .setTitle(title)
                            .setBody(body)
                            .build())
                    .putAllData(data)
                    .setAndroidConfig(AndroidConfig.builder()
                            .setPriority(AndroidConfig.Priority.HIGH)
                            .build())
                    .build();
            String messageId = FirebaseMessaging.getInstance().send(message);
            log.info("[FCM] Sent messageId={} account={} platform={}",
                    messageId, deviceToken.getAccountId(), deviceToken.getPlatform());
        } catch (FirebaseMessagingException exception) {
            String code = exception.getMessagingErrorCode() != null
                    ? exception.getMessagingErrorCode().name()
                    : "UNKNOWN";
            log.warn("[FCM] Send failed account={} code={}: {}",
                    deviceToken.getAccountId(), code, exception.getMessage());
            if ("UNREGISTERED".equals(code) || "INVALID_ARGUMENT".equals(code)) {
                deviceTokenService.unregister(deviceToken.getAccountId(), deviceToken.getToken());
            }
        } catch (Exception exception) {
            log.warn("[FCM] Send failed account={}: {}", deviceToken.getAccountId(), exception.getMessage());
        }
    }

    private static Map<String, String> toStringMap(Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            return new HashMap<>();
        }
        return payload.entrySet().stream()
                .filter(entry -> entry.getKey() != null && entry.getValue() != null)
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> String.valueOf(entry.getValue()),
                        (left, right) -> right,
                        HashMap::new));
    }
}
