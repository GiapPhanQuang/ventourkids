package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.CheckpointProgressRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SameDestinationArrivalInheritanceTest {

    @Mock private TrackingQueryJdbcRepository trackingQueryJdbcRepository;
    @Mock private OperationCheckpointEventRepository checkpointEventRepository;

    private SameDestinationArrivalInheritance inheritance;

    private final UUID tourId = UUID.randomUUID();
    private final UUID journeyId = UUID.randomUUID();
    private final UUID fptDest = UUID.randomUUID();
    private final UUID nicDest = UUID.randomUUID();
    private final UUID fptVisit = UUID.randomUUID();
    private final UUID fptLunch = UUID.randomUUID();
    private final UUID nic = UUID.randomUUID();
    private final UUID fptReturn = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        inheritance = new SameDestinationArrivalInheritance(
                trackingQueryJdbcRepository, checkpointEventRepository);
    }

    @Test
    void inheritsConsecutiveSameDestinationOnly() {
        when(trackingQueryJdbcRepository.findCheckpointsByPlan(tourId)).thenReturn(List.of(
                row(fptVisit, 1, fptDest, "Visit FPT"),
                row(fptLunch, 2, fptDest, "Lunch FPT"),
                row(nic, 3, nicDest, "NIC"),
                row(fptReturn, 4, fptDest, "Return FPT")));
        when(checkpointEventRepository.findByJourneyIdAndCheckpointIdAndEventType(
                eq(journeyId), any(), eq("ARRIVAL"))).thenReturn(Optional.empty());
        when(checkpointEventRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());

        int count = inheritance.inheritFollowingArrivals(
                tourId, journey(journeyId), fptVisit, Instant.parse("2026-09-23T02:00:00Z"), null);

        assertEquals(1, count);
        ArgumentCaptor<OperationCheckpointEvent> captor =
                ArgumentCaptor.forClass(OperationCheckpointEvent.class);
        verify(checkpointEventRepository, times(1)).save(captor.capture());
        assertEquals(fptLunch, captor.getValue().getCheckpointId());
        assertEquals("ARRIVAL", captor.getValue().getEventType());
        assertEquals(SameDestinationArrivalInheritance.SOURCE, captor.getValue().getSource());
    }

    @Test
    void doesNotInheritAcrossDifferentDestination() {
        when(trackingQueryJdbcRepository.findCheckpointsByPlan(tourId)).thenReturn(List.of(
                row(fptLunch, 2, fptDest, "Lunch FPT"),
                row(nic, 3, nicDest, "NIC"),
                row(fptReturn, 4, fptDest, "Return FPT")));

        int count = inheritance.inheritFollowingArrivals(
                tourId, journey(journeyId), fptLunch, Instant.now(), null);

        assertEquals(0, count);
        verify(checkpointEventRepository, never()).save(any());
    }

    @Test
    void skipsWhenDestinationIdMissing() {
        when(trackingQueryJdbcRepository.findCheckpointsByPlan(tourId)).thenReturn(List.of(
                row(fptVisit, 1, null, "Pickup"),
                row(fptLunch, 2, fptDest, "Lunch")));

        int count = inheritance.inheritFollowingArrivals(
                tourId, journey(journeyId), fptVisit, Instant.now(), null);

        assertEquals(0, count);
        verify(checkpointEventRepository, never()).save(any());
    }

    @Test
    void skipsAlreadyArrivedFollower() {
        when(trackingQueryJdbcRepository.findCheckpointsByPlan(tourId)).thenReturn(List.of(
                row(fptVisit, 1, fptDest, "Visit FPT"),
                row(fptLunch, 2, fptDest, "Lunch FPT")));
        when(checkpointEventRepository.findByJourneyIdAndCheckpointIdAndEventType(
                journeyId, fptLunch, "ARRIVAL"))
                .thenReturn(Optional.of(OperationCheckpointEvent.builder()
                        .checkpointId(fptLunch)
                        .eventType("ARRIVAL")
                        .build()));

        int count = inheritance.inheritFollowingArrivals(
                tourId, journey(journeyId), fptVisit, Instant.now(), null);

        assertEquals(0, count);
        verify(checkpointEventRepository, never()).save(any());
    }

    private static CheckpointProgressRow row(UUID id, int order, UUID destinationId, String name) {
        return new CheckpointProgressRow(id, order, "NORMAL", name, destinationId);
    }

    private static VehicleJourney journey(UUID id) {
        return VehicleJourney.builder().id(id).build();
    }
}
