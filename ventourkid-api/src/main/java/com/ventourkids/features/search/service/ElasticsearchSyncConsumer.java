package com.ventourkids.features.search.service;

import com.ventourkids.integration.kafka.DomainEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@ConditionalOnProperty(name = "ventourkids.kafka.enabled", havingValue = "true")
public class ElasticsearchSyncConsumer {
    private final ElasticsearchSyncService syncService;

    public ElasticsearchSyncConsumer(ElasticsearchSyncService syncService) {
        this.syncService = syncService;
    }

    @KafkaListener(
            topics = "${ventourkids.kafka.topics.elasticsearch-sync-events:elasticsearch.sync.events}",
            groupId = "es-sync-group")
    public void handleSyncEvent(DomainEvent event) {
        if (event.payload() instanceof Map<?, ?> payload) {
            syncService.handleSyncEvent(event.eventType(), (Map<String, Object>) payload);
        }
    }
}
