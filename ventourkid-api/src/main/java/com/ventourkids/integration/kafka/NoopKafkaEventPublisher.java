package com.ventourkids.integration.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * No-op Kafka event publisher used when {@code ventourkids.kafka.enabled=false}.
 *
 * <p>This ensures that services injecting {@link KafkaEventPublisher} do not
 * need to check whether Kafka is available — they simply call publish methods
 * and this stub silently drops the events with a TRACE log.
 *
 * <p>Uses {@code @ConditionalOnProperty} instead of {@code @ConditionalOnMissingBean}
 * because this class extends {@link KafkaEventPublisher}: Spring would treat the
 * subclass candidate as already satisfying {@code KafkaEventPublisher} and skip
 * registering the no-op bean entirely.
 */
@Component
@ConditionalOnProperty(name = "ventourkids.kafka.enabled", havingValue = "false", matchIfMissing = true)
public class NoopKafkaEventPublisher extends KafkaEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(NoopKafkaEventPublisher.class);

    public NoopKafkaEventPublisher() {
        super(null, null);
    }

    @Override
    public void publishMediaEvent(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] mediaEvent skipped: {}", eventType);
    }

    @Override
    public void publishAttendanceEvent(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] attendanceEvent skipped: {}", eventType);
    }

    @Override
    public void publishNotificationEvent(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] notificationEvent skipped: {}", eventType);
    }

    @Override
    public void publishNotificationEventAndWait(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] notificationEvent skipped: {}", eventType);
    }

    @Override
    public void publishAuditEvent(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] auditEvent skipped: {}", eventType);
    }

    @Override
    public void publishIncidentEvent(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] incidentEvent skipped: {}", eventType);
    }

    @Override
    public void publishOperationEvent(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] operationEvent skipped: {}", eventType);
    }

    @Override
    public void publishElasticsearchSyncEvent(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] elasticsearchSyncEvent skipped: {}", eventType);
    }

    @Override
    public void publishParentEvent(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] parentEvent skipped: {}", eventType);
    }

    @Override
    public void publishTrackingEvent(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] trackingEvent skipped: {}", eventType);
    }

    @Override
    public void publishTrackingEventAndWait(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] trackingEvent skipped: {}", eventType);
    }

    @Override
    public void publishConsentEvent(String eventType, Object payload) {
        log.trace("[Kafka-NOOP] consentEvent skipped: {}", eventType);
    }

}
