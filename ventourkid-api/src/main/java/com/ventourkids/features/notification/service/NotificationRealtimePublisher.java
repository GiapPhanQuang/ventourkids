package com.ventourkids.features.notification.service;

import com.ventourkids.features.notification.dto.NotificationResponse;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Fan-out in-app notification events to connected browsers via Server-Sent Events.
 * Multiple tabs per account are supported (one {@link SseEmitter} each).
 */
@Service
public class NotificationRealtimePublisher {
    private static final Logger log = LoggerFactory.getLogger(NotificationRealtimePublisher.class);

    public static final String EVENT_NAME = "notification";
    public static final String TYPE_CREATED = "NOTIFICATION_CREATED";
    public static final String TYPE_UNREAD = "UNREAD_COUNT";
    public static final String TYPE_CONNECTED = "CONNECTED";

    /** 30 minutes; EventSource reconnects after timeout/disconnect. */
    private static final long SSE_TIMEOUT_MS = 30L * 60L * 1000L;
    private static final long HEARTBEAT_INTERVAL_SECONDS = 20L;

    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<SseEmitter>> emittersByAccount =
            new ConcurrentHashMap<>();
    private final ScheduledExecutorService heartbeatExecutor;
    private final boolean enabled;

    public NotificationRealtimePublisher(@Value("${notification.sse.enabled:true}") boolean enabled) {
        this.enabled = enabled;
        this.heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "notification-sse-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
        this.heartbeatExecutor.scheduleAtFixedRate(
                this::heartbeat, HEARTBEAT_INTERVAL_SECONDS, HEARTBEAT_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    /**
     * Registers a long-lived SSE connection for the authenticated account.
     * Sends an initial {@code CONNECTED} event with current unread count.
     */
    public SseEmitter subscribe(UUID accountId, long unreadCount) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        if (!enabled || accountId == null) {
            emitter.complete();
            return emitter;
        }

        CopyOnWriteArrayList<SseEmitter> emitters =
                emittersByAccount.computeIfAbsent(accountId, ignored -> new CopyOnWriteArrayList<>());
        emitters.add(emitter);

        Runnable cleanup = () -> removeEmitter(accountId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        Map<String, Object> connected = new LinkedHashMap<>();
        connected.put("type", TYPE_CONNECTED);
        connected.put("unreadCount", unreadCount);
        // Pad + send on a worker so the MVC async dispatch has started and proxies
        // flush the first event instead of buffering until the next heartbeat.
        heartbeatExecutor.execute(() -> {
            try {
                emitter.send(SseEmitter.event().comment("pad-" + " ".repeat(2048)));
            } catch (IOException | IllegalStateException exception) {
                log.debug("SSE pad failed for account={}, removing emitter", accountId);
                removeEmitter(accountId, emitter);
                return;
            }
            sendToEmitter(accountId, emitter, connected);
        });

        return emitter;
    }

    public void publishCreated(UUID accountId, NotificationResponse notification, long unreadCount) {
        if (!enabled || accountId == null || notification == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", TYPE_CREATED);
        payload.put("notification", notification);
        payload.put("unreadCount", unreadCount);
        send(accountId, payload);
    }

    public void publishUnreadCount(UUID accountId, long unreadCount) {
        if (!enabled || accountId == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", TYPE_UNREAD);
        payload.put("unreadCount", unreadCount);
        send(accountId, payload);
    }

    /** Visible for tests — active emitter count for an account. */
    int activeEmitterCount(UUID accountId) {
        CopyOnWriteArrayList<SseEmitter> emitters = emittersByAccount.get(accountId);
        return emitters == null ? 0 : emitters.size();
    }

    private void send(UUID accountId, Map<String, Object> payload) {
        CopyOnWriteArrayList<SseEmitter> emitters = emittersByAccount.get(accountId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : emitters) {
            sendToEmitter(accountId, emitter, payload);
        }
    }

    private void sendToEmitter(UUID accountId, SseEmitter emitter, Map<String, Object> payload) {
        try {
            emitter.send(SseEmitter.event()
                    .name(EVENT_NAME)
                    .data(payload, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException exception) {
            // Client disconnected. Per ResponseBodyEmitter docs, do NOT call completeWithError
            // after a send IOException — the container fires its own error notification, and a
            // completeWithError here dispatches the IOException into the MVC exception handlers
            // (which then fail trying to write JSON into a text/event-stream response).
            log.debug("SSE push failed for account={}, removing emitter", accountId);
            removeEmitter(accountId, emitter);
        }
    }

    private void removeEmitter(UUID accountId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> emitters = emittersByAccount.get(accountId);
        if (emitters == null) {
            return;
        }
        emitters.remove(emitter);
        if (emitters.isEmpty()) {
            emittersByAccount.remove(accountId, emitters);
        }
    }

    private void heartbeat() {
        if (emittersByAccount.isEmpty()) {
            return;
        }
        List<Map.Entry<UUID, CopyOnWriteArrayList<SseEmitter>>> snapshot =
                new ArrayList<>(emittersByAccount.entrySet());
        for (Map.Entry<UUID, CopyOnWriteArrayList<SseEmitter>> entry : snapshot) {
            UUID accountId = entry.getKey();
            for (SseEmitter emitter : entry.getValue()) {
                try {
                    emitter.send(SseEmitter.event().comment("ping"));
                } catch (IOException | IllegalStateException exception) {
                    removeEmitter(accountId, emitter);
                }
            }
        }
    }

    @PreDestroy
    void shutdown() {
        heartbeatExecutor.shutdownNow();
        emittersByAccount.forEach((accountId, emitters) -> {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.complete();
                } catch (Exception ignored) {
                    // shutting down
                }
            }
        });
        emittersByAccount.clear();
    }
}
