package com.ventourkids.features.notification.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.notification.dto.CreateDemoNotificationRequest;
import com.ventourkids.features.notification.dto.NotificationFilter;
import com.ventourkids.features.notification.dto.NotificationPageResponse;
import com.ventourkids.features.notification.dto.NotificationResponse;
import com.ventourkids.features.notification.entity.Notification;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationRecipient;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.repository.NotificationRecipientRepository;
import com.ventourkids.features.notification.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final UUID OTHER_ACCOUNT_ID = UUID.randomUUID();
    private static final UUID RECIPIENT_ID = UUID.randomUUID();

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private NotificationRecipientRepository notificationRecipientRepository;
    @Mock
    private NotificationRealtimePublisher realtimePublisher;
    @Mock
    private FcmPushService fcmPushService;

    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(
                notificationRepository,
                notificationRecipientRepository,
                realtimePublisher,
                fcmPushService,
                true);
    }

    @Test
    void createInApp_skipsWhenNoRecipients() {
        UUID id = notificationService.createInApp(
                NotificationType.SYSTEM,
                NotificationPriority.NORMAL,
                NotificationCategory.ACTIVITY,
                "Title",
                "Body",
                null,
                null,
                Map.of(),
                "DEMO",
                Set.of());

        assertThat(id).isNull();
        verify(notificationRepository, never()).saveAndFlush(any());
        verify(realtimePublisher, never()).publishCreated(any(), any(), any(Long.class));
    }

    @Test
    void createInApp_persistsAndPublishesRealtime() {
        when(notificationRepository.saveAndFlush(any(Notification.class))).thenAnswer(invocation -> {
            Notification notification = invocation.getArgument(0);
            if (notification.getId() == null) {
                ReflectionTestUtils.setField(notification, "id", UUID.randomUUID());
            }
            if (notification.getCreatedAt() == null) {
                ReflectionTestUtils.setField(notification, "createdAt", Instant.now());
            }
            return notification;
        });
        when(notificationRecipientRepository.saveAllAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(notificationRecipientRepository.countByAccountIdAndReadAtIsNull(ACCOUNT_ID)).thenReturn(1L);

        UUID notificationId = notificationService.createInApp(
                NotificationType.SYSTEM,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Demo",
                "Body",
                null,
                null,
                Map.of("actionPath", "/notifications"),
                "DEMO",
                new HashSet<>(List.of(ACCOUNT_ID, ACCOUNT_ID)));

        assertThat(notificationId).isNotNull();
        ArgumentCaptor<List<NotificationRecipient>> recipientsCaptor = ArgumentCaptor.forClass(List.class);
        verify(notificationRecipientRepository).saveAllAndFlush(recipientsCaptor.capture());
        assertThat(recipientsCaptor.getValue()).hasSize(1);
        verify(realtimePublisher).publishCreated(eq(ACCOUNT_ID), any(NotificationResponse.class), eq(1L));
    }

    @Test
    void createInApp_pushesImmediatelyWhenOnlySynchronizationIsActive() {
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            when(notificationRepository.saveAndFlush(any(Notification.class))).thenAnswer(invocation -> {
                Notification notification = invocation.getArgument(0);
                if (notification.getId() == null) {
                    ReflectionTestUtils.setField(notification, "id", UUID.randomUUID());
                }
                if (notification.getCreatedAt() == null) {
                    ReflectionTestUtils.setField(notification, "createdAt", Instant.now());
                }
                return notification;
            });
            when(notificationRecipientRepository.saveAllAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
            when(notificationRecipientRepository.countByAccountIdAndReadAtIsNull(ACCOUNT_ID)).thenReturn(1L);

            notificationService.createInApp(
                    NotificationType.INCIDENT_ALERT,
                    NotificationPriority.HIGH,
                    NotificationCategory.SAFETY,
                    "Cảnh báo: Sự cố tour",
                    "Body",
                    UUID.randomUUID(),
                    "INCIDENT",
                    Map.of("actionPath", "/school-rep/incidents"),
                    "incident.created.staff",
                    Set.of(ACCOUNT_ID));

            verify(realtimePublisher).publishCreated(eq(ACCOUNT_ID), any(NotificationResponse.class), eq(1L));
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void markRead_setsReadAtWhenUnread() {
        Notification notification = Notification.create(
                NotificationType.SYSTEM,
                NotificationPriority.NORMAL,
                NotificationCategory.ACTIVITY,
                "Title",
                "Body",
                null,
                null,
                Map.of(),
                "DEMO");
        ReflectionTestUtils.setField(notification, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(notification, "createdAt", Instant.now());
        NotificationRecipient recipient = NotificationRecipient.forAccount(notification, ACCOUNT_ID);
        ReflectionTestUtils.setField(recipient, "id", RECIPIENT_ID);

        when(notificationRecipientRepository.findByIdAndAccountId(RECIPIENT_ID, ACCOUNT_ID))
                .thenReturn(Optional.of(recipient));
        when(notificationRecipientRepository.save(recipient)).thenReturn(recipient);
        when(notificationRecipientRepository.countByAccountIdAndReadAtIsNull(ACCOUNT_ID)).thenReturn(0L);

        NotificationResponse response = notificationService.markRead(ACCOUNT_ID, RECIPIENT_ID);

        assertThat(response.read()).isTrue();
        assertThat(recipient.getReadAt()).isNotNull();
        verify(realtimePublisher).publishUnreadCount(ACCOUNT_ID, 0L);
    }

    @Test
    void markRead_notFoundThrows() {
        when(notificationRecipientRepository.findByIdAndAccountId(RECIPIENT_ID, ACCOUNT_ID))
                .thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class,
                () -> notificationService.markRead(ACCOUNT_ID, RECIPIENT_ID));

        assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void markRead_otherAccountBlocked() {
        when(notificationRecipientRepository.findByIdAndAccountId(RECIPIENT_ID, ACCOUNT_ID))
                .thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class,
                () -> notificationService.markRead(ACCOUNT_ID, RECIPIENT_ID));

        assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(notificationRecipientRepository, never()).save(any());
    }

    @Test
    void listInbox_returnsMappedPage() {
        Notification notification = Notification.create(
                NotificationType.SYSTEM,
                NotificationPriority.NORMAL,
                NotificationCategory.ACTIVITY,
                "Title",
                "Body",
                null,
                null,
                Map.of(),
                "DEMO");
        ReflectionTestUtils.setField(notification, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(notification, "createdAt", Instant.now());
        NotificationRecipient recipient = NotificationRecipient.forAccount(notification, ACCOUNT_ID);
        ReflectionTestUtils.setField(recipient, "id", RECIPIENT_ID);

        Page<NotificationRecipient> page = new PageImpl<>(List.of(recipient));
        when(notificationRecipientRepository.findInbox(eq(ACCOUNT_ID), eq(false), eq(null), any(Pageable.class)))
                .thenReturn(page);
        when(notificationRecipientRepository.countByAccountIdAndReadAtIsNull(ACCOUNT_ID)).thenReturn(3L);

        NotificationPageResponse result = notificationService.listInbox(ACCOUNT_ID, NotificationFilter.ALL, 0, 20);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).recipientId()).isEqualTo(RECIPIENT_ID);
        assertThat(result.unreadCount()).isEqualTo(3L);
    }

    @Test
    void markAllRead_delegatesAndPublishesUnreadZero() {
        when(notificationRecipientRepository.markAllRead(eq(ACCOUNT_ID), any(Instant.class))).thenReturn(5);

        long updated = notificationService.markAllRead(ACCOUNT_ID);

        assertThat(updated).isEqualTo(5L);
        verify(realtimePublisher).publishUnreadCount(ACCOUNT_ID, 0L);
    }

    @Test
    void createDemo_disabledThrows() {
        NotificationService disabled = new NotificationService(
                notificationRepository,
                notificationRecipientRepository,
                realtimePublisher,
                fcmPushService,
                false);

        AppException ex = assertThrows(AppException.class,
                () -> disabled.createDemo(
                        ACCOUNT_ID,
                        new UsernamePasswordAuthenticationToken(ACCOUNT_ID.toString(), null, List.of()),
                        new CreateDemoNotificationRequest("t", "b", null, null, null, null)));

        assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(ex.getCode()).isEqualTo("NOT_DEMO_DISABLED");
    }

    @Test
    void createDemo_nonAdminCannotTargetOthers() {
        AppException ex = assertThrows(AppException.class,
                () -> notificationService.createDemo(
                        ACCOUNT_ID,
                        new UsernamePasswordAuthenticationToken(
                                ACCOUNT_ID.toString(), null, List.of(new SimpleGrantedAuthority("ROLE_SALES_STAFF"))),
                        new CreateDemoNotificationRequest(
                                "t", "b", NotificationPriority.NORMAL, NotificationCategory.ACTIVITY,
                                "/notifications", List.of(OTHER_ACCOUNT_ID))));

        assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(ex.getCode()).isEqualTo("NOT_DEMO_FORBIDDEN");
    }
}
