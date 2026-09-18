package com.ventourkids.features.search.service;

import com.ventourkids.integration.kafka.DomainEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@ConditionalOnProperty(name = "ventourkids.kafka.enabled", havingValue = "true")
public class ElasticsearchSyncConsumer {
    private static final Logger log = LoggerFactory.getLogger(ElasticsearchSyncConsumer.class);

    private final ElasticsearchSyncService syncService;

    public ElasticsearchSyncConsumer(ElasticsearchSyncService syncService) {
        this.syncService = syncService;
    }

    @KafkaListener(
            topics = "${ventourkids.kafka.topics.elasticsearch-sync-events:elasticsearch.sync.events}",
            groupId = "es-sync-group")
    public void handleSyncEvent(DomainEvent event) {
        if (!(event.payload() instanceof Map<?, ?> payload)) {
            log.warn("Skip Elasticsearch sync event with non-map payload: {}", event.eventType());
            return;
        }
        try {
            syncService.handleSyncEvent(event.eventType(), (Map<String, Object>) payload);
        } catch (RuntimeException exception) {
            // Search indexing is best-effort; do not poison the partition with endless retries.
            log.error(
                    "Unhandled Elasticsearch sync failure for eventType={}: {}",
                    event.eventType(),
                    exception.getMessage(),
                    exception);
        }
    }
}
