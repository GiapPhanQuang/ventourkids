package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.OpsDto.StartJourneyRequest;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link VehicleJourneyService} — mã TC: JOURNEY (xem tracking_TDD_implementation_plan §B).
 */
class VehicleJourneyServiceTest {

    private static final UUID PLAN = UUID.randomUUID();
    private static final UUID VEHICLE = UUID.randomUUID();
    private static final UUID ACTOR = UUID.randomUUID();

    private VehicleJourneyRepository repository;
    private VehicleJourneyService service;

    @BeforeEach
    void setUp() {
        repository = mock(VehicleJourneyRepository.class);
        service = new VehicleJourneyService(repository);
        when(repository.save(any(VehicleJourney.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
        // JOURNEY-TC-001 — startJourney → status IN_TRANSIT + departedAt
    void startJourneySetsInTransit() {
        StartJourneyRequest req = StartJourneyRequest.builder()
                .operationPlanId(PLAN).operationVehicleId(VEHICLE).build();

        VehicleJourney journey = service.startJourney(req, ACTOR);

        assertEquals("IN_TRANSIT", journey.getStatus());
        assertNotNull(journey.getDepartedAt());
        assertEquals(ACTOR, journey.getStartedByAccountId());
    }

    @Test
        // JOURNEY-TC-002 — updateJourneyStatus ARRIVED → set arrivedAt
    void updateStatusArrivedSetsArrivedAt() {
        UUID journeyId = UUID.randomUUID();
        VehicleJourney journey = VehicleJourney.builder().operationPlanId(PLAN).status("IN_TRANSIT").build();
        when(repository.findById(journeyId)).thenReturn(Optional.of(journey));

        VehicleJourney result = service.updateJourneyStatus(journeyId, "ARRIVED", ACTOR);

        assertEquals("ARRIVED", result.getStatus());
        assertNotNull(result.getArrivedAt());
    }

    @Test
        // JOURNEY-TC-003 — updateJourneyStatus COMPLETED → set completedAt + completedBy
    void updateStatusCompletedSetsCompletion() {
        UUID journeyId = UUID.randomUUID();
        VehicleJourney journey = VehicleJourney.builder().operationPlanId(PLAN).status("ARRIVED").build();
        when(repository.findById(journeyId)).thenReturn(Optional.of(journey));

        VehicleJourney result = service.updateJourneyStatus(journeyId, "COMPLETED", ACTOR);

        assertEquals("COMPLETED", result.getStatus());
        assertNotNull(result.getCompletedAt());
        assertEquals(ACTOR, result.getCompletedByAccountId());
    }

    @Test
        // JOURNEY-TC-004 — updateJourneyStatus journey không tồn tại → IllegalArgumentException
    void updateStatusThrowsWhenJourneyMissing() {
        UUID journeyId = UUID.randomUUID();
        when(repository.findById(journeyId)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> service.updateJourneyStatus(journeyId, "ARRIVED", ACTOR));
    }

    @Test
        // JOURNEY-TC-005 — getJourneysByPlan uỷ quyền repository
    void getJourneysByPlanDelegates() {
        service.getJourneysByPlan(PLAN);
        verify(repository).findByOperationPlanId(PLAN);
    }
}
