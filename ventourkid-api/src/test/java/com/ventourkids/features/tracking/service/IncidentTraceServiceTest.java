package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.IncidentTraceDto;
import com.ventourkids.features.tracking.dto.LastKnownLocationDto;
import com.ventourkids.features.tracking.dto.TrackerLocationDto;
import com.ventourkids.features.tracking.dto.TrailPointDto;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackerState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IncidentTraceServiceTest {
    private LastKnownLocationService lastKnownLocationService;
    private TrackingTrailService trackingTrailService;
    private LocationSnapshotService locationSnapshotService;
    private IncidentTraceService incidentTraceService;

    @BeforeEach
    void setUp() {
        lastKnownLocationService = mock(LastKnownLocationService.class);
        trackingTrailService = mock(TrackingTrailService.class);
        locationSnapshotService = mock(LocationSnapshotService.class);
        incidentTraceService = new IncidentTraceService(lastKnownLocationService, trackingTrailService, locationSnapshotService);
    }

    @Test
    void returnsStudentLocationAndTrailWhenAssigned() {
        UUID studentId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        LastKnownLocationDto lastKnown = new LastKnownLocationDto(
                assignmentId, AssignmentTargetType.SELECTED_STUDENT, studentId,
                new BigDecimal("21.0"), new BigDecimal("105.8"), Instant.now(),
                TrackerState.ACTIVE, 10L, 85, "GPS");

        when(lastKnownLocationService.getLastKnownLocation(eq(studentId), eq(planId))).thenReturn(Optional.of(lastKnown));
        when(trackingTrailService.getTrail(eq(assignmentId), any(), any())).thenReturn(List.of(
                new TrailPointDto(new BigDecimal("21.0"), new BigDecimal("105.8"), new BigDecimal("5.0"), "GPS", 85, Instant.now())
        ));

        IncidentTraceDto res = incidentTraceService.getIncidentTrace(studentId, planId, null, null);
        assertThat(res.selectedStudentLocation()).isNotNull();
        assertThat(res.trailPoints()).hasSize(1);
        assertThat(res.checkpointContext()).isEqualTo("CHECKPOINT_OK");
    }

    @Test
    void fallsBackToVehicleWhenUnassigned() {
        UUID studentId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        when(lastKnownLocationService.getLastKnownLocation(eq(studentId), eq(planId))).thenReturn(Optional.empty());

        TrackerLocationDto vehicleLoc = new TrackerLocationDto(
                UUID.randomUUID(), AssignmentTargetType.VEHICLE, UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("21.0"), new BigDecimal("105.8"), new BigDecimal("5.0"),
                TrackerState.ACTIVE, 90, 95, "GPS", Instant.now(), 5L, true);

        when(locationSnapshotService.locationsForOperationPlan(eq(planId), eq("ADMIN"))).thenReturn(List.of(vehicleLoc));

        IncidentTraceDto res = incidentTraceService.getIncidentTrace(studentId, planId, null, null);
        assertThat(res.selectedStudentLocation()).isNull();
        assertThat(res.vehicleLocation()).isNotNull();
        assertThat(res.checkpointContext()).isEqualTo("CHECKPOINT_PENDING_CONTEXT");
    }
}
