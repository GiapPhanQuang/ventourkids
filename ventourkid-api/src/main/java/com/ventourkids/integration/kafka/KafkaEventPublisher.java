package com.ventourkids.integration.kafka;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

/**
 * Central Kafka event publisher for VentourKids.
 *
 * <p>Provides fire-and-forget publishing with:
 * <ul>
 *   <li>Prometheus counters for sent / error events per topic</li>
 *   <li>Async callback logging for delivery confirmation</li>
 *   <li>Conditional activation — only active when {@code ventourkids.kafka.enabled=true}</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "ventourkids.kafka.enabled", havingValue = "true")
public class KafkaEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventPublisher.class);

    private final KafkaTemplate<String, DomainEvent> kafkaTemplate;
    private final MeterRegistry meterRegistry;

    @Value("${ventourkids.kafka.topics.media-events:media.events}")
    private String mediaEventsTopic;

    @Value("${ventourkids.kafka.topics.attendance-events:attendance.events}")
    private String attendanceEventsTopic;

    @Value("${ventourkids.kafka.topics.notification-events:notification.events}")
    private String notificationEventsTopic;

    @Value("${ventourkids.kafka.topics.audit-events:audit.events}")
    private String auditEventsTopic;

    @Value("${ventourkids.kafka.topics.incident-events:incident.events}")
    private String incidentEventsTopic;

    @Value("${ventourkids.kafka.topics.operation-events:operation.events}")
    private String operationEventsTopic;

    @Value("${ventourkids.kafka.topics.elasticsearch-sync-events:elasticsearch.sync.events}")
    private String elasticsearchSyncEventsTopic;

    @Value("${ventourkids.kafka.topics.parent-events:parent.events}")
    private String parentEventsTopic;

    @Value("${ventourkids.kafka.topics.tracking-events:tracking.telemetry.v1}")
    private String trackingEventsTopic;

    @Value("${ventourkids.kafka.topics.consent-events:consent.events}")
    private String consentEventsTopic;

    public KafkaEventPublisher(KafkaTemplate<String, DomainEvent> kafkaTemplate,
                               MeterRegistry meterRegistry) {
        this.kafkaTemplate = kafkaTemplate;
        this.meterRegistry = meterRegistry;
    }

    // -------------------------------------------------------------------------
    // Domain-specific publish helpers
    // -------------------------------------------------------------------------

    public void publishMediaEvent(String eventType, Object payload) {
        publish(mediaEventsTopic, eventType, "media", payload);
    }

    public void publishAttendanceEvent(String eventType, Object payload) {
        publish(attendanceEventsTopic, eventType, "attendance", payload);
    }

    public void publishNotificationEvent(String eventType, Object payload) {
        publish(notificationEventsTopic, eventType, "notification", payload);
    }

    public void publishNotificationEventAndWait(String eventType, Object payload) {
        publish(notificationEventsTopic, eventType, "notification", payload).join();
    }

    public void publishAuditEvent(String eventType, Object payload) {
        publish(auditEventsTopic, eventType, "audit", payload);
    }

    public void publishIncidentEvent(String eventType, Object payload) {
        publish(incidentEventsTopic, eventType, "incident", payload);
    }

    public void publishOperationEvent(String eventType, Object payload) {
        publish(operationEventsTopic, eventType, "operation", payload);
    }

    public void publishElasticsearchSyncEvent(String eventType, Object payload) {
        publish(elasticsearchSyncEventsTopic, eventType, "elasticsearch", payload);
    }

    public void publishParentEvent(String eventType, Object payload) {
        publish(parentEventsTopic, eventType, "parent", payload);
    }

    public void publishTrackingEvent(String eventType, Object payload) {
        publish(trackingEventsTopic, eventType, "tracking", payload);
    }

    public void publishTrackingEventAndWait(String eventType, Object payload) {
        publish(trackingEventsTopic, eventType, "tracking", payload).join();
    }

    public void publishConsentEvent(String eventType, Object payload) {
        publish(consentEventsTopic, eventType, "consent", payload);
    }

    // -------------------------------------------------------------------------
    // Core send
    // -------------------------------------------------------------------------

    private CompletableFuture<SendResult<String, DomainEvent>> publish(
            String topic,
            String eventType,
            String domain,
            Object payload) {
        DomainEvent event = DomainEvent.of(eventType, domain, payload);
        CompletableFuture<SendResult<String, DomainEvent>> future =
                kafkaTemplate.send(topic, event.eventId(), event);

        future.whenComplete((result, ex) -> {
            if (ex == null) {
                log.debug("[Kafka] Sent {} → topic={} partition={} offset={}",
                        eventType, topic,
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
                sentCounter(topic).increment();
            } else {
                log.error("[Kafka] Failed to send {} → topic={}: {}", eventType, topic, ex.getMessage(), ex);
                errorCounter(topic).increment();
            }
        });
        return future;
    }

    private Counter sentCounter(String topic) {
        return Counter.builder("kafka.producer.topic.record.send.total")
                .tag("topic", topic)
                .register(meterRegistry);
    }

    private Counter errorCounter(String topic) {
        return Counter.builder("kafka.producer.topic.record.error.total")
                .tag("topic", topic)
                .register(meterRegistry);
    }
}
