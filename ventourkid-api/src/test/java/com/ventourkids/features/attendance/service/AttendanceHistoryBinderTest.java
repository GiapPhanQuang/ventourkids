package com.ventourkids.features.attendance.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AttendanceHistoryBinderTest {

    private static final Instant PICKUP_START = Instant.parse("2026-08-13T00:00:00Z");
    private static final Instant ALIGHTING_START = Instant.parse("2026-08-13T03:00:00Z");
    private static final Instant BOARDING_START = Instant.parse("2026-08-13T09:00:00Z");

    @Test
    void keepsSessionOnStoredPlanItemEvenIfAnotherStopIsCloserInTime() {
        UUID pickupId = UUID.randomUUID();
        UUID destinationId = UUID.randomUUID();
        UUID pickupCheckpoint = UUID.randomUUID();
        UUID destinationCheckpoint = UUID.randomUUID();
        UUID bus = UUID.randomUUID();

        AttendanceHistoryBinder.ActivityRef pickup =
                activity(pickupId, pickupCheckpoint, PICKUP_START, null, "BOARDING");
        AttendanceHistoryBinder.ActivityRef destination =
                activity(destinationId, destinationCheckpoint, BOARDING_START, null, "BOARDING");

        AttendanceHistoryBinder.SessionRef latePickup = session(
                pickupId, pickupCheckpoint, bus, "CLOSED", BOARDING_START.plusSeconds(360));

        assertThat(AttendanceHistoryBinder.assignActivityId(latePickup, List.of(pickup, destination)))
                .isEqualTo(pickupId);

        List<AttendanceHistoryBinder.SessionRef> pickupHistory = AttendanceHistoryBinder.matchingSessions(
                pickup, List.of(pickup, destination), List.of(latePickup), true);
        List<AttendanceHistoryBinder.SessionRef> destinationHistory = AttendanceHistoryBinder.matchingSessions(
                destination, List.of(pickup, destination), List.of(latePickup), true);

        assertThat(pickupHistory).extracting(AttendanceHistoryBinder.SessionRef::sessionId)
                .containsExactly(latePickup.sessionId());
        assertThat(destinationHistory).isEmpty();
    }

    @Test
    void doesNotMixAlightingAndBoardingAtTheSameDestination() {
        UUID alightingId = UUID.randomUUID();
        UUID boardingId = UUID.randomUUID();
        UUID checkpoint = UUID.randomUUID();
        UUID bus = UUID.randomUUID();

        AttendanceHistoryBinder.ActivityRef alighting =
                activity(alightingId, checkpoint, ALIGHTING_START, null, "ALIGHTING");
        AttendanceHistoryBinder.ActivityRef boarding =
                activity(boardingId, checkpoint, BOARDING_START, null, "BOARDING");

        AttendanceHistoryBinder.SessionRef alightingSession = session(
                alightingId, checkpoint, bus, "CLOSED", ALIGHTING_START.plusSeconds(120));
        AttendanceHistoryBinder.SessionRef boardingSession = session(
                boardingId, checkpoint, bus, "CLOSED", BOARDING_START.plusSeconds(360));
        List<AttendanceHistoryBinder.SessionRef> sessions = List.of(alightingSession, boardingSession);

        assertThat(AttendanceHistoryBinder.matchingSessions(
                alighting, List.of(alighting, boarding), sessions, true))
                .extracting(AttendanceHistoryBinder.SessionRef::sessionId)
                .containsExactly(alightingSession.sessionId());
        assertThat(AttendanceHistoryBinder.matchingSessions(
                boarding, List.of(alighting, boarding), sessions, true))
                .extracting(AttendanceHistoryBinder.SessionRef::sessionId)
                .containsExactly(boardingSession.sessionId());
    }

    @Test
    void includesSiblingPlanItemsOnTheSameCheckpointAndLeg() {
        UUID bus1Item = UUID.randomUUID();
        UUID bus2Item = UUID.randomUUID();
        UUID checkpoint = UUID.randomUUID();
        UUID bus1 = UUID.randomUUID();
        UUID bus2 = UUID.randomUUID();

        AttendanceHistoryBinder.ActivityRef first =
                activity(bus1Item, checkpoint, PICKUP_START, bus1, "BOARDING");
        AttendanceHistoryBinder.ActivityRef second =
                activity(bus2Item, checkpoint, PICKUP_START, bus2, "BOARDING");

        AttendanceHistoryBinder.SessionRef session1 = session(
                bus1Item, checkpoint, bus1, "CLOSED", PICKUP_START.plusSeconds(30));
        AttendanceHistoryBinder.SessionRef session2 = session(
                bus2Item, checkpoint, bus2, "CLOSED", PICKUP_START.plusSeconds(45));

        assertThat(AttendanceHistoryBinder.matchingSessions(
                first, List.of(first, second), List.of(session1, session2), true))
                .extracting(AttendanceHistoryBinder.SessionRef::sessionId)
                .containsExactlyInAnyOrder(session1.sessionId(), session2.sessionId());
    }

    @Test
    void presentFromAnySessionWinsOverLaterAbsent() {
        Instant presentAt = ALIGHTING_START.plusSeconds(60);
        Instant absentAt = ALIGHTING_START.plusSeconds(300);

        assertThat(AttendanceHistoryBinder.preferRecord("ABSENT", absentAt, "PRESENT", presentAt)).isFalse();
        assertThat(AttendanceHistoryBinder.preferRecord("PRESENT", presentAt, "ABSENT", absentAt)).isTrue();
        assertThat(AttendanceHistoryBinder.preferRecord("PENDING", absentAt, "PRESENT", presentAt)).isFalse();
        assertThat(AttendanceHistoryBinder.preferRecord("ABSENT", absentAt, "ABSENT", presentAt)).isTrue();
    }

    private static AttendanceHistoryBinder.ActivityRef activity(
            UUID planItemId,
            UUID checkpointId,
            Instant plannedStart,
            UUID operationVehicleId,
            String legType) {
        return new AttendanceHistoryBinder.ActivityRef(
                planItemId, checkpointId, plannedStart, operationVehicleId, legType);
    }

    private static AttendanceHistoryBinder.SessionRef session(
            UUID planItemId,
            UUID checkpointId,
            UUID operationVehicleId,
            String status,
            Instant startedAt) {
        return new AttendanceHistoryBinder.SessionRef(
                UUID.randomUUID(),
                checkpointId,
                planItemId,
                operationVehicleId,
                status,
                startedAt);
    }
}
