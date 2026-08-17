package com.ventourkids.features.authorization.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.integration.sms.SmsClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class ConsentDeliveryListener {
    private static final Logger log = LoggerFactory.getLogger(ConsentDeliveryListener.class);

    private final EmailClient emailClient;
    private final SmsClient smsClient;
    private final NotificationService notificationService;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public ConsentDeliveryListener(EmailClient emailClient, SmsClient smsClient,
            NotificationService notificationService, JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.emailClient = emailClient;
        this.smsClient = smsClient;
        this.notificationService = notificationService;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Async("consentDeliveryExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void deliver(ConsentDeliveryRequestedEvent event) {
        List<String> channels = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        if (StringUtils.hasText(event.parentEmail())) {
            try {
                emailClient.sendConsentInvitation(event.parentEmail(), event.studentName(), event.tourName(), event.consentUrl());
                channels.add("EMAIL");
            } catch (RuntimeException exception) {
                errors.add("EMAIL: " + safeMessage(exception));
                errors.add("EMAIL: delivery failed; SMS fallback is disabled");
            }
        } else {
            errors.add("EMAIL: parent email is missing");
        }

        if (event.accountId() != null) {
            try {
                notificationService.createInApp(NotificationType.SYSTEM, NotificationPriority.HIGH,
                        NotificationCategory.ACTIVITY, "Cần xác nhận đồng thuận dữ liệu",
                        "Vui lòng xác nhận đồng thuận khuôn mặt và điều khoản chuyến cho " + event.studentName(), event.operationPlanId(),
                        "OPERATION_PLAN", Map.of("actionPath", "/consent/" + tokenFrom(event.consentUrl())),
                        "PARENT_CONSENT_REQUESTED", Set.of(event.accountId()));
                channels.add("IN_APP");
            } catch (RuntimeException exception) {
                errors.add("IN_APP: " + safeMessage(exception));
            }
        }

        String status = channels.isEmpty() ? "FAILED" : "SENT";
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("consentDeliveryStatus", status);
        patch.put("consentDeliveryChannels", channels);
        patch.put("consentDeliveryErrors", errors);
        patch.put("consentDeliveryCompletedAt", Instant.now().toString());
        updateAttrs(event.linkId(), patch);
        log.info("Consent delivery {} for roster student {} through {}", status, event.rosterStudentId(), channels);
    }

    private void sendSmsFallback(ConsentDeliveryRequestedEvent event, List<String> channels, List<String> errors) {
        if (!StringUtils.hasText(event.parentPhone())) return;
        try {
            smsClient.sendText(event.parentPhone(), "VentourKids: Xác nhận đồng thuận cho "
                    + event.studentName() + ": " + event.consentUrl());
            channels.add("SMS_FALLBACK");
        } catch (RuntimeException exception) {
            errors.add("SMS_FALLBACK: " + safeMessage(exception));
        }
    }

    private void updateAttrs(java.util.UUID linkId, Map<String, Object> patch) {
        try {
            jdbc.update("UPDATE parent_links SET attrs=attrs || CAST(? AS jsonb),updated_at=now() WHERE id=?",
                    objectMapper.writeValueAsString(patch), linkId);
        } catch (Exception exception) {
            log.error("Cannot persist consent delivery result for link {}: {}", linkId, safeMessage(exception), exception);
        }
    }

    private String tokenFrom(String url) {
        return url.substring(url.lastIndexOf('/') + 1);
    }

    private String safeMessage(Throwable exception) {
        return StringUtils.hasText(exception.getMessage()) ? exception.getMessage() : exception.getClass().getSimpleName();
    }
}
