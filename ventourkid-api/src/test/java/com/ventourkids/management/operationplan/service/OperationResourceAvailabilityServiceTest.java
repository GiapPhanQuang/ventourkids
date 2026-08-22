package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OperationResourceAvailabilityServiceTest {
    @Mock private OperationPlanRepository planRepository;
    @Mock private OperationVehicleRepository vehicleRepository;
    @Mock private OperationCheckpointRepository checkpointRepository;

    private OperationResourceAvailabilityService service;

    @BeforeEach
    void setUp() {
        service = new OperationResourceAvailabilityService(planRepository, vehicleRepository, checkpointRepository);
    }

    @Test
    void validateGuide_allowsBackToBackReservations() {
        UUID candidateId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        stubOtherGuideReservation(candidateId, otherId, guideId,
                Instant.parse("2026-08-01T08:00:00Z"), Instant.parse("2026-08-01T10:00:00Z"),
                Instant.parse("2026-08-01T10:00:00Z"), Instant.parse("2026-08-01T12:00:00Z"));

        assertThatCode(() -> service.validateGuide(candidateId, guideId)).doesNotThrowAnyException();
    }

    @Test
    void validateGuide_rejectsOverlappingApprovedReservation() {
        UUID candidateId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        stubOtherGuideReservation(candidateId, otherId, guideId,
                Instant.parse("2026-08-01T08:00:00Z"), Instant.parse("2026-08-01T10:00:00Z"),
                Instant.parse("2026-08-01T09:59:00Z"), Instant.parse("2026-08-01T12:00:00Z"));

        assertThatThrownBy(() -> service.validateGuide(candidateId, guideId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_RESOURCE_TIME_CONFLICT");
    }

    @Test
    void validateGuide_allowsCompletedOtherPlan() {
        UUID candidateId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();

        OperationPlan otherPlan = new OperationPlan();
        otherPlan.setId(otherId);
        otherPlan.setStatus(OperationPlanStatus.COMPLETED);
        OperationVehicle otherVehicle = new OperationVehicle();
        otherVehicle.setId(UUID.randomUUID());
        otherVehicle.setOperationPlanId(otherId);
        otherVehicle.setTourGuideProfileId(guideId);

        when(vehicleRepository.findByTourGuideProfileId(guideId)).thenReturn(List.of(otherVehicle));
        when(planRepository.findById(otherId)).thenReturn(Optional.of(otherPlan));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(candidateId))
                .thenReturn(window(candidateId,
                        Instant.parse("2026-08-01T08:00:00Z"), Instant.parse("2026-08-01T10:00:00Z")));

        assertThatCode(() -> service.validateGuide(candidateId, guideId)).doesNotThrowAnyException();
    }

    @Test
    void validatePlanResources_validatesAssignedGuide() {
        UUID planId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();

        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        plan.setStatus(OperationPlanStatus.APPROVED);

        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setOperationPlanId(planId);
        vehicle.setTourGuideProfileId(guideId);

        OperationPlan otherPlan = new OperationPlan();
        otherPlan.setId(otherId);
        otherPlan.setStatus(OperationPlanStatus.READY);
        OperationVehicle otherVehicle = new OperationVehicle();
        otherVehicle.setId(UUID.randomUUID());
        otherVehicle.setOperationPlanId(otherId);
        otherVehicle.setTourGuideProfileId(guideId);

        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)).thenReturn(List.of(vehicle));
        when(vehicleRepository.findByTourGuideProfileId(guideId)).thenReturn(List.of(otherVehicle));
        when(planRepository.findById(otherId)).thenReturn(Optional.of(otherPlan));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId))
                .thenReturn(window(planId,
                        Instant.parse("2026-08-01T08:00:00Z"), Instant.parse("2026-08-01T10:00:00Z")));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(otherId))
                .thenReturn(window(otherId,
                        Instant.parse("2026-08-01T09:00:00Z"), Instant.parse("2026-08-01T11:00:00Z")));

        assertThatThrownBy(() -> service.validatePlanResources(plan))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_RESOURCE_TIME_CONFLICT");
    }

    @Test
    void validatePlate_allowsBackToBackReservations() {
        UUID candidateId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        stubOtherPlateReservation(candidateId, otherId, "51B-123.45", "51B12345",
                Instant.parse("2026-08-01T08:00:00Z"), Instant.parse("2026-08-01T10:00:00Z"),
                Instant.parse("2026-08-01T10:00:00Z"), Instant.parse("2026-08-01T12:00:00Z"));

        assertThatCode(() -> service.validatePlate(candidateId, "51B 123.45", UUID.randomUUID()))
                .doesNotThrowAnyException();
    }

    @Test
    void validatePlate_rejectsOverlappingApprovedReservation() {
        UUID candidateId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        stubOtherPlateReservation(candidateId, otherId, "51B12345", "51B12345",
                Instant.parse("2026-08-01T08:00:00Z"), Instant.parse("2026-08-01T10:00:00Z"),
                Instant.parse("2026-08-01T09:59:00Z"), Instant.parse("2026-08-01T12:00:00Z"));

        assertThatThrownBy(() -> service.validatePlate(candidateId, "51B-123.45", UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_RESOURCE_TIME_CONFLICT");
    }

    @Test
    void validatePlate_rejectsDuplicatePlateOnSamePlan() {
        UUID planId = UUID.randomUUID();
        UUID otherRowId = UUID.randomUUID();
        OperationVehicle other = new OperationVehicle();
        other.setId(otherRowId);
        other.setOperationPlanId(planId);
        other.setPlateNumber("51B-123.45");
        when(vehicleRepository.findByNormalizedPlateNumber("51B12345")).thenReturn(List.of(other));

        assertThatThrownBy(() -> service.validatePlate(planId, "51B12345", UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_PLATE_DUPLICATE_ON_PLAN");
    }

    private void stubOtherGuideReservation(UUID candidateId, UUID otherId, UUID guideId,
            Instant candidateStart, Instant candidateEnd, Instant otherStart, Instant otherEnd) {
        OperationPlan otherPlan = new OperationPlan();
        otherPlan.setId(otherId);
        otherPlan.setStatus(OperationPlanStatus.APPROVED);
        OperationVehicle otherVehicle = new OperationVehicle();
        otherVehicle.setId(UUID.randomUUID());
        otherVehicle.setOperationPlanId(otherId);
        otherVehicle.setTourGuideProfileId(guideId);

        when(vehicleRepository.findByTourGuideProfileId(guideId)).thenReturn(List.of(otherVehicle));
        when(planRepository.findById(otherId)).thenReturn(Optional.of(otherPlan));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(candidateId))
                .thenReturn(window(candidateId, candidateStart, candidateEnd));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(otherId))
                .thenReturn(window(otherId, otherStart, otherEnd));
    }

    private void stubOtherPlateReservation(UUID candidateId, UUID otherId, String storedPlate, String normalized,
            Instant candidateStart, Instant candidateEnd, Instant otherStart, Instant otherEnd) {
        OperationPlan otherPlan = new OperationPlan();
        otherPlan.setId(otherId);
        otherPlan.setStatus(OperationPlanStatus.APPROVED);
        OperationVehicle otherVehicle = new OperationVehicle();
        otherVehicle.setId(UUID.randomUUID());
        otherVehicle.setOperationPlanId(otherId);
        otherVehicle.setPlateNumber(storedPlate);

        when(vehicleRepository.findByNormalizedPlateNumber(normalized)).thenReturn(List.of(otherVehicle));
        when(planRepository.findById(otherId)).thenReturn(Optional.of(otherPlan));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(candidateId))
                .thenReturn(window(candidateId, candidateStart, candidateEnd));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(otherId))
                .thenReturn(window(otherId, otherStart, otherEnd));
    }

    private List<OperationCheckpoint> window(UUID planId, Instant pickupAt, Instant dropoffAt) {
        OperationCheckpoint pickup = new OperationCheckpoint();
        pickup.setOperationPlanId(planId);
        pickup.setSortOrder(0);
        pickup.setKind("PICKUP");
        pickup.setPlannedStart(pickupAt);
        OperationCheckpoint dropoff = new OperationCheckpoint();
        dropoff.setOperationPlanId(planId);
        dropoff.setSortOrder(1);
        dropoff.setKind("DROPOFF");
        dropoff.setPlannedStart(dropoffAt);
        return List.of(pickup, dropoff);
    }
}
