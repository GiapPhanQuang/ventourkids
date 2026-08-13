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
 * <p>Topics are grouped by domain per active requirement:
 * <ul>
 *   <li>media.events          – upload, moderation, face processing</li>
 *   <li>attendance.events     – face & manual attendance</li>
 *   <li>notification.events   – push/email/SMS dispatch</li>
 *   <li>elasticsearch.sync.events – Elasticsearch data synchronization</li>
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

    @Value("${ventourkids.kafka.topics.elasticsearch-sync-events:elasticsearch.sync.events}")
    private String elasticsearchSyncEventsTopic;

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
    public NewTopic elasticsearchSyncEventsTopic() {
        return TopicBuilder.name(elasticsearchSyncEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
