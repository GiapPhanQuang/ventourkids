package com.ventourkids.management.tourcatalog.event;

import com.ventourkids.features.search.service.ElasticsearchSyncService;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Plain {@code @EventListener} here used to race the publishing transaction: every event is
 * published from inside a {@code @Transactional} TourPackageServiceImpl method, but {@code @Async}
 * dispatches the listener on a separate thread/DB connection the instant publishEvent() is called
 * — not after the surrounding transaction commits. syncTourPackage() re-reads the row from the DB
 * (ElasticsearchSyncService#findTourPackageForIndex), so that connection could see the row missing
 * entirely (CREATE) or still holding its pre-update values (UPDATE/PUBLISHED/STATUS_CHANGED) under
 * READ COMMITTED, depending on which finished first. {@code @TransactionalEventListener(phase =
 * AFTER_COMMIT)} defers dispatch until the transaction has actually committed, so the DB read below
 * is guaranteed to see it; {@code @Async} is kept so ES being slow/down still can't block the
 * request thread. Requires an active transaction around every publishEvent() call to fire at all
 * (default fallbackExecution = false) — true for every call site today (see TourPackageServiceImpl).
 */
@Component
public class TourPackageSearchSyncListener {
    private static final Logger log = LoggerFactory.getLogger(TourPackageSearchSyncListener.class);

    private final ElasticsearchSyncService elasticsearchSyncService;

    public TourPackageSearchSyncListener(ElasticsearchSyncService elasticsearchSyncService) {
        this.elasticsearchSyncService = elasticsearchSyncService;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCreated(TourPackageCreatedEvent event) {
        sync("TOUR_PACKAGE_CREATED", payload(event.tourPackageId().toString()));
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUpdated(TourPackageUpdatedEvent event) {
        sync("TOUR_PACKAGE_UPDATED", payload(event.tourPackageId().toString()));
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPublished(TourPackagePublishedEvent event) {
        sync("TOUR_PACKAGE_PUBLISHED", payload(event.tourPackageId().toString()));
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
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
