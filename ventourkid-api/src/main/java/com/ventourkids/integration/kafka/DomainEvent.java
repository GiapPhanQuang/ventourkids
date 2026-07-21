package com.ventourkids.integration.kafka;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.UUID;

/**
 * Generic Kafka domain event envelope used across all VentourKids topics.
 *
 * <p>All events share a common structure:
 * <pre>
 * {
 *   "eventId":   "...",   // unique per event
 *   "eventType": "...",   // e.g. MEDIA_UPLOADED, MEDIA_FACE_PROCESSED
 *   "domain":    "...",   // media | attendance | incident | ...
 *   "occurredAt": "...",  // ISO-8601 UTC
 *   "payload":   { ... }  // domain-specific data
 * }
 * </pre>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DomainEvent(
        String eventId,
        String eventType,
        String domain,
        Instant occurredAt,
        Object payload
) {
    /**
     * Creates a new event with a generated UUID and current timestamp.
     */
    public static DomainEvent of(String eventType, String domain, Object payload) {
        return new DomainEvent(
                UUID.randomUUID().toString(),
                eventType,
                domain,
                Instant.now(),
                payload);
    }
}
