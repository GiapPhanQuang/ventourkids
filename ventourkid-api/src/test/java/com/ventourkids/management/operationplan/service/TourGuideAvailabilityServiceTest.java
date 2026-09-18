package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.dto.TourGuideAvailabilityResponse;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.TourGuideAvailabilityJdbcRepository;
import com.ventourkids.management.operationplan.repository.TourGuideAvailabilityJdbcRepository.ConflictRow;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import com.ventourkids.management.tourguide.service.TourGuideService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TourGuideAvailabilityServiceTest {

    @Mock private OperationPlanRepository planRepository;
    @Mock private OperationCheckpointRepository checkpointRepository;
    @Mock private TourGuideService tourGuideService;
    @Mock private TourGuideAvailabilityJdbcRepository availabilityRepository;

    private TourGuideAvailabilityService service;

    @BeforeEach
    void setUp() {
        service = new TourGuideAvailabilityService(
                planRepository, checkpointRepository, tourGuideService, availabilityRepository);
    }

    @Test
    void searchForPlan_marksInProgressAndOverlap() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        UUID otherPlanId = UUID.randomUUID();

        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId))
                .thenReturn(window(
                        Instant.parse("2026-08-10T08:00:00Z"),
                        Instant.parse("2026-08-10T16:00:00Z")));

        TourGuideResponse guide = new TourGuideResponse(
                guideId, "HDV01", TourGuideStatus.ACTIVE, null, null,
                UUID.randomUUID(), "Nguyen Van A", "a@test.vn", "0901000001",
                Instant.now(), Instant.now());
        when(tourGuideService.findAll(TourGuideStatus.ACTIVE, "Nguyen")).thenReturn(List.of(guide));

        when(availabilityRepository.loadConflicts(eq(planId), any())).thenReturn(Map.of(
                guideId, List.of(new ConflictRow(
                        guideId, otherPlanId, OperationPlanStatus.IN_PROGRESS,
                        LocalDate.of(2026, 8, 10),
                        Instant.parse("2026-08-10T09:00:00Z"),
                        Instant.parse("2026-08-10T12:00:00Z"),
                        "VEHICLE_PRIMARY"))));

        List<TourGuideAvailabilityResponse> result = service.searchForPlan(planId, "Nguyen");

        assertThat(result).hasSize(1);
        TourGuideAvailabilityResponse row = result.get(0);
        assertThat(row.availabilityStatus()).isEqualTo("IN_PROGRESS");
        assertThat(row.available()).isFalse();
        assertThat(row.inProgressElsewhere()).isTrue();
        assertThat(row.timeOverlap()).isTrue();
        assertThat(row.conflicts()).hasSize(1);
        assertThat(row.summary()).contains("Đang thực thi");
    }

    @Test
    void searchForPlan_availableWhenNoConflicts() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId)).thenReturn(List.of());

        TourGuideResponse guide = new TourGuideResponse(
                guideId, "HDV02", TourGuideStatus.ACTIVE, null, null,
                UUID.randomUUID(), "Tran Thi B", "b@test.vn", "0901000002",
                Instant.now(), Instant.now());
        when(tourGuideService.findAll(TourGuideStatus.ACTIVE, "Tran")).thenReturn(List.of(guide));
        when(availabilityRepository.loadConflicts(eq(planId), any())).thenReturn(Map.of());

        List<TourGuideAvailabilityResponse> result = service.searchForPlan(planId, "Tran");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).availabilityStatus()).isEqualTo("AVAILABLE");
        assertThat(result.get(0).available()).isTrue();
        assertThat(result.get(0).summary()).isEqualTo("Rảnh");
    }

    private List<OperationCheckpoint> window(Instant pickupAt, Instant dropoffAt) {
        OperationCheckpoint pickup = new OperationCheckpoint();
        pickup.setKind("PICKUP");
        pickup.setSortOrder(0);
        pickup.setPlannedStart(pickupAt);
        OperationCheckpoint dropoff = new OperationCheckpoint();
        dropoff.setKind("DROPOFF");
        dropoff.setSortOrder(1);
        dropoff.setPlannedStart(dropoffAt);
        return List.of(pickup, dropoff);
    }
}
