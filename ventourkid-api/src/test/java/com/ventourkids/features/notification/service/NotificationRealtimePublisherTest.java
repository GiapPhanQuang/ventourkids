package com.ventourkids.features.notification.service;

import com.ventourkids.features.notification.dto.NotificationResponse;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationRealtimePublisherTest {

    private NotificationRealtimePublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new NotificationRealtimePublisher(true);
    }

    @AfterEach
    void tearDown() {
        publisher.shutdown();
    }

    @Test
    void subscribe_registersEmitterAndSendsConnected() {
        UUID accountId = UUID.randomUUID();
        SseEmitter emitter = publisher.subscribe(accountId, 3L);

        assertThat(emitter).isNotNull();
        assertThat(publisher.activeEmitterCount(accountId)).isEqualTo(1);
    }

    @Test
    void publishCreated_reachesSubscribedEmitter() throws Exception {
        UUID accountId = UUID.randomUUID();
        SseEmitter emitter = publisher.subscribe(accountId, 0L);
        AtomicInteger completed = new AtomicInteger();
        emitter.onCompletion(completed::incrementAndGet);

        NotificationResponse notification = new NotificationResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                NotificationType.SYSTEM,
                NotificationPriority.NORMAL,
                NotificationCategory.ACTIVITY,
                "Demo",
                "Body",
                null,
                null,
                Map.of("actionPath", "/notifications"),
                "DEMO",
                false,
                null,
                Instant.now());

        publisher.publishCreated(accountId, notification, 2L);

        // Still registered after successful send
        assertThat(publisher.activeEmitterCount(accountId)).isEqualTo(1);
    }

    @Test
    void publishCreated_skipsWhenDisabled() {
        NotificationRealtimePublisher disabled = new NotificationRealtimePublisher(false);
        try {
            UUID accountId = UUID.randomUUID();
            SseEmitter emitter = disabled.subscribe(accountId, 1L);
            assertThat(disabled.activeEmitterCount(accountId)).isZero();
            assertThat(emitter).isNotNull();

            disabled.publishCreated(accountId, null, 0L);
            assertThat(disabled.activeEmitterCount(accountId)).isZero();
        } finally {
            disabled.shutdown();
        }
    }

    @Test
    void publishUnreadCount_doesNotFailWithoutSubscribers() {
        publisher.publishUnreadCount(UUID.randomUUID(), 5L);
        assertThat(publisher.activeEmitterCount(UUID.randomUUID())).isZero();
    }
}
