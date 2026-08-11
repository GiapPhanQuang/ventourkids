package com.ventourkids.management.tourcatalog.event;

import com.ventourkids.features.search.service.ElasticsearchSyncService;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class TourPackageSearchSyncListener {
    private static final Logger log = LoggerFactory.getLogger(TourPackageSearchSyncListener.class);

    private final ElasticsearchSyncService elasticsearchSyncService;

    public TourPackageSearchSyncListener(ElasticsearchSyncService elasticsearchSyncService) {
        this.elasticsearchSyncService = elasticsearchSyncService;
    }

    @Async
    @EventListener
    public void onCreated(TourPackageCreatedEvent event) {
        sync("TOUR_PACKAGE_CREATED", payload(event.tourPackageId().toString()));
    }

    @Async
    @EventListener
    public void onUpdated(TourPackageUpdatedEvent event) {
        sync("TOUR_PACKAGE_UPDATED", payload(event.tourPackageId().toString()));
    }

    @Async
    @EventListener
    public void onPublished(TourPackagePublishedEvent event) {
        sync("TOUR_PACKAGE_PUBLISHED", payload(event.tourPackageId().toString()));
    }

    @Async
    @EventListener
    public void onStatusChanged(TourPackageStatusChangedEvent event) {
        Map<String, Object> body = payload(event.tourPackageId().toString());
        body.put("fromStatus", event.fromStatus().name());
        body.put("toStatus", event.toStatus().name());
        sync("TOUR_PACKAGE_STATUS_CHANGED", body);
    }

    private void sync(String eventType, Map<String, Object> payload) {
        try {
            elasticsearchSyncService.handleSyncEvent(eventType, payload);
        } catch (RuntimeException exception) {
            log.warn("Tour package Elasticsearch sync skipped for {}: {}", eventType, exception.getMessage());
        }
    }

    private Map<String, Object> payload(String tourPackageId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tourPackageId", tourPackageId);
        return body;
    }
}
