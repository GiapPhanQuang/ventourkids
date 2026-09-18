package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.TrackingContractDto.CheckpointVehicleArrivalView;
import com.ventourkids.features.tracking.dto.TrackingContractDto.CheckpointView;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuideLocationSnapshotServiceTest {

    @Test
    void treatsCompletedAndCancelledPlansAsTrackingEnded() {
        assertTrue(GuideLocationSnapshotService.isTrackingEnded("COMPLETED"));
        assertTrue(GuideLocationSnapshotService.isTrackingEnded("cancelled"));
        assertFalse(GuideLocationSnapshotService.isTrackingEnded("IN_PROGRESS"));
        assertFalse(GuideLocationSnapshotService.isTrackingEnded(null));
        assertFalse(GuideLocationSnapshotService.isTrackingEnded(""));
    }

    @Test
    void scopedProgressFollowsOneVehicleNotTheOtherBus() {
        UUID mine = UUID.randomUUID();
        CheckpointView pickup = checkpoint("Đón", List.of(
                arrival(mine, "ARRIVED", Instant.parse("2026-09-07T01:00:00Z"), null)));
        CheckpointView museum = checkpoint("Bảo tàng", List.of());
        CheckpointView dropoff = checkpoint("Trả", List.of());

        GuideLocationSnapshotService.applyVehicleScopedProgress(List.of(pickup, museum, dropoff));

        assertEquals("ARRIVED", pickup.getProgressStatus());
        assertEquals("PENDING", museum.getProgressStatus());
        assertEquals("PENDING", dropoff.getProgressStatus());
    }

    @Test
    void firstStopWithoutArrivalIsCurrentForThatVehicle() {
        CheckpointView pickup = checkpoint("Đón", List.of());
        CheckpointView museum = checkpoint("Bảo tàng", List.of());

        GuideLocationSnapshotService.applyVehicleScopedProgress(List.of(pickup, museum));

        assertEquals("CURRENT", pickup.getProgressStatus());
        assertEquals("PENDING", museum.getProgressStatus());
    }

    private static CheckpointView checkpoint(String name, List<CheckpointVehicleArrivalView> arrivals) {
        CheckpointView view = new CheckpointView();
        view.setId(UUID.randomUUID());
        view.setName(name);
        view.setVehicleArrivals(arrivals);
        return view;
    }

    private static CheckpointVehicleArrivalView arrival(
            UUID vehicleId, String status, Instant arrivedAt, Instant completedAt) {
        return CheckpointVehicleArrivalView.builder()
                .operationVehicleId(vehicleId)
                .progressStatus(status)
                .arrivedAt(arrivedAt)
                .completedAt(completedAt)
                .build();
    }
}
