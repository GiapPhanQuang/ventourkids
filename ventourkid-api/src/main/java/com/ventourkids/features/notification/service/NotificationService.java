package com.ventourkids.features.notification.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.notification.dto.CreateDemoNotificationRequest;
import com.ventourkids.features.notification.dto.NotificationFilter;
import com.ventourkids.features.notification.dto.NotificationPageResponse;
import com.ventourkids.features.notification.dto.NotificationResponse;
import com.ventourkids.features.notification.dto.UnreadCountResponse;
import com.ventourkids.features.notification.entity.Notification;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationRecipient;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.repository.NotificationRecipientRepository;
import com.ventourkids.features.notification.repository.NotificationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationRecipientRepository notificationRecipientRepository;
    private final NotificationRealtimePublisher realtimePublisher;
    private final FcmPushService fcmPushService;
    private final boolean demoEnabled;

    public NotificationService(NotificationRepository notificationRepository,
                               NotificationRecipientRepository notificationRecipientRepository,
                               NotificationRealtimePublisher realtimePublisher,
                               FcmPushService fcmPushService,
                               @Value("${notification.demo.enabled:true}") boolean demoEnabled) {
        this.notificationRepository = notificationRepository;
        this.notificationRecipientRepository = notificationRecipientRepository;
        this.realtimePublisher = realtimePublisher;
        this.fcmPushService = fcmPushService;
        this.demoEnabled = demoEnabled;
    }

    /**
     * REQUIRES_NEW: {@code @TransactionalEventListener(AFTER_COMMIT)} chạy trong
     * {@code afterCompletion} của TX gốc — lúc đó synchronization vẫn active nên
     * {@code REQUIRED} sẽ “join” TX đã commit → Hibernate báo "no transaction is in progress".
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UUID createInApp(NotificationType type,
                            NotificationPriority priority,
                            NotificationCategory category,
                            String title,
                            String body,
                            UUID referenceId,
                            String referenceType,
                            Map<String, Object> payload,
                            String sourceEvent,
                            Set<UUID> recipientAccountIds) {
        List<NotificationRecipient> recipients = persistInApp(
                type, priority, category, title, body, referenceId, referenceType, payload, sourceEvent, recipientAccountIds);
        if (recipients.isEmpty()) {
            return null;
        }
        notifyRecipients(recipients);
        return recipients.get(0).getNotification().getId();
    }

    @Transactional
    public NotificationResponse createDemo(UUID callerAccountId,
                                           Authentication authentication,
                                           CreateDemoNotificationRequest request) {
        if (!demoEnabled) {
            throw new AppException("NOT_DEMO_DISABLED", "Demo notification API is disabled", HttpStatus.FORBIDDEN);
        }
        if (request == null || !StringUtils.hasText(request.title()) || !StringUtils.hasText(request.body())) {
            throw new AppException("NOT_VALIDATION", "Title and body are required", HttpStatus.BAD_REQUEST);
        }

        LinkedHashSet<UUID> targets = new LinkedHashSet<>();
        if (request.accountIds() != null && !request.accountIds().isEmpty()) {
            if (!isAdmin(authentication)) {
                throw new AppException("NOT_DEMO_FORBIDDEN",
                        "Only ADMIN can send demo notifications to other accounts", HttpStatus.FORBIDDEN);
            }
            targets.addAll(request.accountIds());
        } else {
            targets.add(callerAccountId);
        }
        targets.remove(null);
        if (targets.isEmpty()) {
            throw new AppException("NOT_VALIDATION", "No recipients", HttpStatus.BAD_REQUEST);
        }

        NotificationPriority priority = request.priority() != null ? request.priority() : NotificationPriority.NORMAL;
        NotificationCategory category = request.category() != null ? request.category() : NotificationCategory.ACTIVITY;
        Map<String, Object> payload = Map.of(
                "actionPath", StringUtils.hasText(request.actionPath()) ? request.actionPath().trim() : "/notifications");

        List<NotificationRecipient> recipients = persistInApp(
                NotificationType.SYSTEM,
                priority,
                category,
                request.title().trim(),
                request.body().trim(),
                null,
                null,
                payload,
                "DEMO",
                targets);
        notifyRecipients(recipients);

        return recipients.stream()
                .filter(recipient -> callerAccountId.equals(recipient.getAccountId()))
                .findFirst()
                .map(this::toResponse)
                .orElseGet(() -> toResponse(recipients.get(0)));
    }

    @Transactional(readOnly = true)
    public NotificationPageResponse listInbox(UUID accountId, NotificationFilter filter, int page, int size) {
        boolean unreadOnly = filter == NotificationFilter.UNREAD;
        NotificationCategory category = switch (filter) {
            case ACTIVITY -> NotificationCategory.ACTIVITY;
            case SAFETY -> NotificationCategory.SAFETY;
            default -> null;
        };
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
        Page<NotificationRecipient> result = notificationRecipientRepository.findInbox(
                accountId, unreadOnly, category, pageable);
        long unreadCount = notificationRecipientRepository.countByAccountIdAndReadAtIsNull(accountId);
        List<NotificationResponse> items = result.getContent().stream().map(this::toResponse).toList();
        return new NotificationPageResponse(
                items,
                result.getTotalElements(),
                result.getTotalPages(),
                result.getNumber(),
                result.getSize(),
                unreadCount);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse unreadCount(UUID accountId) {
        return new UnreadCountResponse(notificationRecipientRepository.countByAccountIdAndReadAtIsNull(accountId));
    }

    @Transactional
    public NotificationResponse markRead(UUID accountId, UUID recipientId) {
        NotificationRecipient recipient = notificationRecipientRepository.findByIdAndAccountId(recipientId, accountId)
                .orElseThrow(() -> new AppException("NOT_RECIPIENT_NOT_FOUND",
                        "Notification not found", HttpStatus.NOT_FOUND));
        if (recipient.getReadAt() == null) {
            recipient.setReadAt(Instant.now());
            notificationRecipientRepository.save(recipient);
            long unread = notificationRecipientRepository.countByAccountIdAndReadAtIsNull(accountId);
            realtimePublisher.publishUnreadCount(accountId, unread);
        }
        return toResponse(recipient);
    }

    @Transactional
    public long markAllRead(UUID accountId) {
        long updated = notificationRecipientRepository.markAllRead(accountId, Instant.now());
        realtimePublisher.publishUnreadCount(accountId, 0);
        return updated;
    }

    private List<NotificationRecipient> persistInApp(NotificationType type,
                                                       NotificationPriority priority,
                                                       NotificationCategory category,
                                                       String title,
                                                       String body,
                                                       UUID referenceId,
                                                       String referenceType,
                                                       Map<String, Object> payload,
                                                       String sourceEvent,
                                                       Set<UUID> recipientAccountIds) {
        if (recipientAccountIds == null || recipientAccountIds.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<UUID> uniqueRecipients = new LinkedHashSet<>(recipientAccountIds);
        uniqueRecipients.remove(null);
        if (uniqueRecipients.isEmpty()) {
            return List.of();
        }

        Notification notification = Notification.create(
                type, priority, category, title, body, referenceId, referenceType, payload, sourceEvent);
        // Assign ID only at persist time so Spring Data uses persist() (not merge on assigned id).
        notification = notificationRepository.saveAndFlush(notification);

        List<NotificationRecipient> recipients = new ArrayList<>();
        for (UUID accountId : uniqueRecipients) {
            recipients.add(NotificationRecipient.forAccount(notification, accountId));
        }
        return notificationRecipientRepository.saveAllAndFlush(recipients);
    }

    private void notifyRecipients(List<NotificationRecipient> recipients) {
        for (NotificationRecipient recipient : recipients) {
            UUID accountId = recipient.getAccountId();
            long unread = notificationRecipientRepository.countByAccountIdAndReadAtIsNull(accountId);
            NotificationResponse response = toResponse(recipient);
            // Push SSE/FCM after the *current* TX commits (either the REQUIRES_NEW TX from
            // createInApp, or the outer TX if called directly).  We must NOT use a nested
            // runAfterCommit here — when createInApp is invoked from a
            // @TransactionalEventListener(AFTER_COMMIT) the synchronization manager is still
            // active for the outer TX's afterCompletion phase, so registering another hook
            // would attach it to the *outer* TX cleanup instead of the REQUIRES_NEW TX,
            // causing the SSE push to fire only after the full listener chain finishes (late
            // or missed entirely).  Capturing unread count before commit is fine: data was
            // written with saveAllAndFlush so the count is accurate in this TX.
            scheduleRealtimePush(accountId, response, unread);
        }
    }

    private void scheduleRealtimePush(UUID accountId, NotificationResponse response, long unread) {
        // Incident/booking listeners run in AFTER_COMMIT of the *outer* TX. At that point
        // synchronization can still look "active" even though no transaction remains, so an
        // afterCommit hook registered here never fires — in-app rows persist (REST/bell click
        // works) but SSE never reaches the open browser tab. Only delay the push when a real
        // transaction is still in progress.
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                private boolean pushed;

                private void pushOnce() {
                    if (pushed) {
                        return;
                    }
                    pushed = true;
                    realtimePublisher.publishCreated(accountId, response, unread);
                    fcmPushService.pushToAccounts(Set.of(accountId), response);
                }

                @Override
                public void afterCommit() {
                    pushOnce();
                }

                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_COMMITTED) {
                        pushOnce();
                    }
                }
            });
            return;
        }
        realtimePublisher.publishCreated(accountId, response, unread);
        fcmPushService.pushToAccounts(Set.of(accountId), response);
    }

    private boolean isAdmin(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String value = authority.getAuthority();
            if ("ROLE_ADMIN".equals(value) || "ADMIN".equals(value)) {
                return true;
            }
        }
        return false;
    }

    private NotificationResponse toResponse(NotificationRecipient recipient) {
        Notification notification = recipient.getNotification();
        return new NotificationResponse(
                recipient.getId(),
                notification.getId(),
                notification.getType(),
                notification.getPriority(),
                notification.getCategory(),
                notification.getTitle(),
                notification.getBody(),
                notification.getReferenceId(),
                notification.getReferenceType(),
                notification.getPayload(),
                notification.getSourceEvent(),
                recipient.getReadAt() != null,
                recipient.getReadAt(),
                notification.getCreatedAt());
    }
}
