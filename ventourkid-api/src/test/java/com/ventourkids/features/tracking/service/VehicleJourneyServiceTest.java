package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VehicleJourneyServiceTest {

    @Mock private VehicleJourneyRepository vehicleJourneyRepository;

    private VehicleJourneyService service;

    private final UUID planId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final Instant completedAt = Instant.parse("2026-09-26T08:00:00Z");

    @BeforeEach
    void setUp() {
        service = new VehicleJourneyService(vehicleJourneyRepository);
    }

    @Test
    void completeOpenJourneysClosesActiveRowsAndSkipsTerminalOnes() {
        VehicleJourney active = journey("AT_CHECKPOINT");
        VehicleJourney arrived = journey("ARRIVED");
        arrived.setArrivedAt(Instant.parse("2026-09-26T07:00:00Z"));
        VehicleJourney completed = journey("COMPLETED");
        VehicleJourney cancelled = journey("CANCELLED");
        when(vehicleJourneyRepository.findByOperationPlanId(planId))
                .thenReturn(List.of(active, arrived, completed, cancelled));

        service.completeOpenJourneys(planId, actorId, completedAt);

        assertEquals("COMPLETED", active.getStatus());
        assertEquals(completedAt, active.getArrivedAt());
        assertEquals(completedAt, active.getCompletedAt());
        assertEquals(actorId, active.getCompletedByAccountId());
        assertEquals("COMPLETED", arrived.getStatus());
        assertEquals(Instant.parse("2026-09-26T07:00:00Z"), arrived.getArrivedAt());
        assertEquals(completedAt, arrived.getCompletedAt());
        assertEquals("COMPLETED", completed.getStatus());
        assertNull(completed.getCompletedAt());
        assertEquals("CANCELLED", cancelled.getStatus());
        verify(vehicleJourneyRepository).save(active);
        verify(vehicleJourneyRepository).save(arrived);
        verify(vehicleJourneyRepository, never()).save(completed);
        verify(vehicleJourneyRepository, never()).save(cancelled);
    }

    private VehicleJourney journey(String status) {
        return VehicleJourney.builder()
                .id(UUID.randomUUID())
                .operationPlanId(planId)
                .operationVehicleId(UUID.randomUUID())
                .serviceDate(LocalDate.of(2026, 9, 26))
                .status(status)
                .build();
    }
}
