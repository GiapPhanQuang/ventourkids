package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TrackingSseService {
    private static final long STREAM_TIMEOUT_MS = Duration.ofMinutes(30).toMillis();
    private static final Duration STREAM_RETENTION = Duration.ofMinutes(15);
    private static final long STREAM_MAX_LENGTH = 10_000L;
    private final StringRedisTemplate redisTemplate;
    private final TrackingRealtimeTicketService ticketService;
    private final TrackingAuditPersistenceService auditService;
    private final ObjectMapper objectMapper;
    private final Map<UUID, Client> clients = new ConcurrentHashMap<>();

    public TrackingSseService(
            StringRedisTemplate redisTemplate,
            TrackingRealtimeTicketService ticketService,
            TrackingAuditPersistenceService auditService,
            ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.ticketService = ticketService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public SseEmitter open(
            String ticket,
            String lastEventId,
            String requestId,
            String ipAddress,
            String userAgent) {
        TrackingRealtimeTicketService.TicketClaims claims = ticketService.consume(ticket);
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        UUID clientId = UUID.randomUUID();
        Client client = new Client(clientId, claims, emitter, requestId, ipAddress, userAgent);
        clients.put(clientId, client);

        emitter.onCompletion(() -> close(client, "COMPLETED"));
        emitter.onTimeout(() -> close(client, "TIMEOUT"));
        emitter.onError(error -> close(client, "ERROR"));
        audit(client, TrackingAuditAction.STREAM_OPENED, "ALLOWED", "OPENED");

        replay(client, lastEventId);
        send(client, "0", "stream.ready", Map.of(
                "operationPlanId", claims.operationPlanId(),
                "expiresAt", Instant.now().plusMillis(STREAM_TIMEOUT_MS)));
        return emitter;
    }

    @EventListener
    public void onRealtimeEvent(TrackingRealtimeEvent event) {
        String eventId = persist(event);
        clients.values().stream()
                .filter(client -> event.operationPlanId().equals(client.claims().operationPlanId()))
                .filter(client -> visible(client, event.data(), event.eventType()))
                .forEach(client -> send(client, eventId, event.eventType(), sanitize(client, event.data())));
    }

    @Scheduled(fixedDelay = 15_000L)
    public void heartbeat() {
        clients.values().forEach(client -> send(client, null, "heartbeat", Map.of("at", Instant.now())));
    }

    private String persist(TrackingRealtimeEvent event) {
        String fallbackId = event.id();
        try {
            Map<String, String> values = new LinkedHashMap<>();
            values.put("eventType", event.eventType());
            values.put("data", objectMapper.writeValueAsString(event.data()));
            values.put("occurredAt", event.occurredAt().toString());
            String key = streamKey(event.operationPlanId());
            RecordId id = redisTemplate.opsForStream().add(
                    StreamRecords.string(values).withStreamKey(key));
            redisTemplate.opsForStream().trim(key, STREAM_MAX_LENGTH, true);
            redisTemplate.expire(key, STREAM_RETENTION);
            return id == null ? fallbackId : id.getValue();
        } catch (Exception ignored) {
            return fallbackId;
        }
    }

    private void replay(Client client, String lastEventId) {
        if (lastEventId == null || lastEventId.isBlank() || "0".equals(lastEventId)) {
            return;
        }
        try {
            List<MapRecord<String, Object, Object>> records = redisTemplate.opsForStream().read(
                    StreamReadOptions.empty().count(500),
                    StreamOffset.create(streamKey(client.claims().operationPlanId()), ReadOffset.from(lastEventId)));
            if (records == null) {
                return;
            }
            for (MapRecord<String, Object, Object> record : records) {
                String eventType = String.valueOf(record.getValue().get("eventType"));
                JsonNode data = objectMapper.readTree(String.valueOf(record.getValue().get("data")));
                if (visible(client, data, eventType)) {
                    send(client, record.getId().getValue(), eventType, sanitize(client, data));
                }
            }
        } catch (Exception ignored) {
            send(client, null, "stream.reset", Map.of("reason", "REPLAY_WINDOW_UNAVAILABLE"));
        }
    }

    private boolean visible(Client client, Object data, String eventType) {
        JsonNode node = data instanceof JsonNode jsonNode ? jsonNode : objectMapper.valueToTree(data);
        JsonNode assignmentNode = node == null ? null : node.get("assignmentId");
        if (assignmentNode != null && !assignmentNode.isNull()) {
            try {
                return client.claims().visibleAssignmentIds().contains(UUID.fromString(assignmentNode.asText()));
            } catch (IllegalArgumentException ignored) {
                return false;
            }
        }
        return !Set.of("location.updated", "eta.updated", "checkpoint.updated", "device.state.changed")
                .contains(eventType);
    }

    private Object sanitize(Client client, Object data) {
        JsonNode node = data instanceof JsonNode jsonNode
                ? jsonNode.deepCopy()
                : objectMapper.valueToTree(data);
        if ((client.claims().role().equals("PARENT")
                || client.claims().role().equals("SCHOOL_REPRESENTATIVE"))
                && node instanceof ObjectNode objectNode) {
            objectNode.remove(List.of("deviceId", "targetId"));
        }
        return node;
    }

    private void send(Client client, String eventId, String eventType, Object data) {
        try {
            SseEmitter.SseEventBuilder builder = SseEmitter.event().name(eventType).data(data);
            if (eventId != null) {
                builder.id(eventId);
            }
            client.emitter().send(builder);
        } catch (IOException | IllegalStateException exception) {
            client.emitter().complete();
            close(client, "DISCONNECTED");
        }
    }

    private void close(Client client, String reason) {
        if (clients.remove(client.id(), client)) {
            audit(client, TrackingAuditAction.STREAM_CLOSED, "ALLOWED", reason);
        }
    }

    private void audit(Client client, TrackingAuditAction action, String result, String state) {
        try {
            auditService.record(
                    client.claims().accountId(),
                    client.claims().role(),
                    client.claims().operationPlanId(),
                    null,
                    null,
                    null,
                    action,
                    null,
                    result,
                    client.requestId(),
                    client.ipAddress(),
                    client.userAgent(),
                    json(Map.of("streamState", state, "clientId", client.id())));
        } catch (RuntimeException ignored) {
            // A telemetry stream must not be torn down because audit storage is temporarily unavailable.
        }
    }

    private String json(Map<String, ?> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ignored) {
            return "{}";
        }
    }

    private String streamKey(UUID operationPlanId) {
        return "tracking:stream:" + operationPlanId;
    }

    private record Client(
            UUID id,
            TrackingRealtimeTicketService.TicketClaims claims,
            SseEmitter emitter,
            String requestId,
            String ipAddress,
            String userAgent) {
    }
}
