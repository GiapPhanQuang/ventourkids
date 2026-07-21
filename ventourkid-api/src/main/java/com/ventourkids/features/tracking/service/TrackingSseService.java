package com.ventourkids.features.tracking.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Slf4j
@Service
public class TrackingSseService {

    private static final long STREAM_TIMEOUT_MS = Duration.ofMinutes(30).toMillis();

    private final TrackingRealtimeTicketService ticketService;
    private final Map<UUID, CopyOnWriteArrayList<Client>> clientsByOperation = new ConcurrentHashMap<>();

    public TrackingSseService(TrackingRealtimeTicketService ticketService) {
        this.ticketService = ticketService;
    }

    public SseEmitter open(String ticket) {
        TrackingRealtimeTicketService.TicketClaims claims = ticketService.consume(ticket);
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        Client client = new Client(UUID.randomUUID(), claims, emitter);
        clientsByOperation.computeIfAbsent(claims.operationPlanId(), key -> new CopyOnWriteArrayList<>()).add(client);

        emitter.onCompletion(() -> remove(client));
        emitter.onTimeout(() -> remove(client));
        emitter.onError(error -> remove(client));

        send(client, "stream.ready", Map.of(
                "operationPlanId", claims.operationPlanId(),
                "expiresAt", Instant.now().plusMillis(STREAM_TIMEOUT_MS).toString()));
        return emitter;
    }

    public void publishEvent(UUID operationPlanId, String eventName, Object data) {
        if (operationPlanId == null) {
            return;
        }
        CopyOnWriteArrayList<Client> clients = clientsByOperation.get(operationPlanId);
        if (clients == null || clients.isEmpty()) {
            return;
        }
        for (Client client : clients) {
            send(client, eventName, data);
        }
    }

    private void send(Client client, String eventName, Object data) {
        try {
            client.emitter().send(SseEmitter.event().name(eventName).data(data));
        } catch (IOException | IllegalStateException exception) {
            remove(client);
        }
    }

    private void remove(Client client) {
        CopyOnWriteArrayList<Client> clients = clientsByOperation.get(client.claims().operationPlanId());
        if (clients != null) {
            clients.remove(client);
        }
        try {
            client.emitter().complete();
        } catch (Exception ignored) {
            // already closed
        }
    }

    private record Client(UUID id, TrackingRealtimeTicketService.TicketClaims claims, SseEmitter emitter) {}
}
