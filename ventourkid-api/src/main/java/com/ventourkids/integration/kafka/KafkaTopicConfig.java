package com.ventourkids.integration.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Kafka topic definitions for VentourKids.
 *
 * <p>Topics are grouped by domain per the OPS implementation document:
 * <ul>
 *   <li>media.events    – upload, moderation, face processing</li>
 *   <li>attendance.events – face & manual attendance</li>
 *   <li>notification.events – push/email/SMS dispatch</li>
 *   <li>audit.events    – security and action audit log</li>
 *   <li>incident.events – incident reports, missing-student alerts</li>
 *   <li>operation.events – booking, roster, tour plan</li>
 * </ul>
 *
 * <p>Auto-create is also enabled on the broker, so these beans serve as
 * authoritative topic declarations (partitions, retention, etc.).
 */
@Configuration
@ConditionalOnProperty(name = "ventourkids.kafka.enabled", havingValue = "true")
public class KafkaTopicConfig {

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

    @Value("${ventourkids.kafka.topics.consent-events:consent.events}")
    private String consentEventsTopic;

    @Bean
    public NewTopic mediaEventsTopic() {
        return TopicBuilder.name(mediaEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic attendanceEventsTopic() {
        return TopicBuilder.name(attendanceEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic notificationEventsTopic() {
        return TopicBuilder.name(notificationEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic auditEventsTopic() {
        return TopicBuilder.name(auditEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic incidentEventsTopic() {
        return TopicBuilder.name(incidentEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic operationEventsTopic() {
        return TopicBuilder.name(operationEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic elasticsearchSyncEventsTopic() {
        return TopicBuilder.name(elasticsearchSyncEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic parentEventsTopic() {
        return TopicBuilder.name(parentEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic consentEventsTopic() {
        return TopicBuilder.name(consentEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
