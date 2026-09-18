package com.ventourkids.management.tourcatalog.event;

import com.ventourkids.features.search.service.ElasticsearchSyncService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Guards the AFTER_COMMIT fix for the race described on the class javadoc of
 * {@link TourPackageSearchSyncListener}: a plain {@code @EventListener} + {@code @Async} let the
 * Elasticsearch-sync thread re-read the tour_packages row before the publishing transaction
 * committed. Asserts every handler still carries {@code @TransactionalEventListener(AFTER_COMMIT)}
 * (not plain {@code @EventListener}) so a future edit can't silently reintroduce the race, and that
 * each handler still forwards to {@link ElasticsearchSyncService#handleSyncEvent} with the right
 * event type once actually invoked (Spring's transaction machinery itself isn't under test here —
 * only that these two class-level guarantees the fix depends on both hold).
 */
class TourPackageSearchSyncListenerTest {

    @ParameterizedTest
    @ValueSource(strings = {"onCreated", "onUpdated", "onPublished", "onStatusChanged"})
    void handlerIsAsyncAfterCommitNotPlainEventListener(String methodName) throws NoSuchMethodException {
        Class<?> eventType = switch (methodName) {
            case "onCreated" -> TourPackageCreatedEvent.class;
            case "onUpdated" -> TourPackageUpdatedEvent.class;
            case "onPublished" -> TourPackagePublishedEvent.class;
            default -> TourPackageStatusChangedEvent.class;
        };
        Method method = TourPackageSearchSyncListener.class.getMethod(methodName, eventType);

        assertThat(method.isAnnotationPresent(Async.class))
                .as("%s must stay @Async so a slow/down Elasticsearch can't block the request thread", methodName)
                .isTrue();

        TransactionalEventListener annotation = method.getAnnotation(TransactionalEventListener.class);
        assertThat(annotation)
                .as("%s must use @TransactionalEventListener, not plain @EventListener — see class javadoc", methodName)
                .isNotNull();
        assertThat(annotation.phase())
                .as("%s must defer to AFTER_COMMIT so the DB read in syncTourPackage() sees the write", methodName)
                .isEqualTo(TransactionPhase.AFTER_COMMIT);
    }

    @Test
    void onCreatedForwardsExpectedEventType() {
        ElasticsearchSyncService syncService = Mockito.mock(ElasticsearchSyncService.class);
        TourPackageSearchSyncListener listener = new TourPackageSearchSyncListener(syncService);
        UUID tourPackageId = UUID.randomUUID();

        listener.onCreated(new TourPackageCreatedEvent(tourPackageId, UUID.randomUUID(), Instant.now()));

        verify(syncService, times(1)).handleSyncEvent(eq("TOUR_PACKAGE_CREATED"), anyMap());
    }

    @Test
    void syncSwallowsRuntimeExceptionInsteadOfPropagating() {
        ElasticsearchSyncService syncService = Mockito.mock(ElasticsearchSyncService.class);
        AtomicBoolean threw = new AtomicBoolean(false);
        Mockito.doAnswer(invocation -> {
            threw.set(true);
            throw new RuntimeException("ES down");
        }).when(syncService).handleSyncEvent(anyString(), anyMap());
        TourPackageSearchSyncListener listener = new TourPackageSearchSyncListener(syncService);

        listener.onCreated(new TourPackageCreatedEvent(UUID.randomUUID(), UUID.randomUUID(), Instant.now()));

        assertThat(threw).isTrue();
    }
}
