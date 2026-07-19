package com.ventourkids.features.tracking.controller;

import com.ventourkids.features.tracking.dto.TrackerLocationDto;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.service.LocationSnapshotService;
import com.ventourkids.features.tracking.service.RouteEtaService;
import com.ventourkids.features.tracking.service.TrackingScopeService;
import com.ventourkids.features.tracking.testutil.TelemetryTestFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LocationSnapshotControllerTest {
    private MockMvc mockMvc;
    private LocationSnapshotService locationSnapshotService;
    private RouteEtaService routeEtaService;
    private TrackingScopeService trackingScopeService;

    @BeforeEach
    void setUp() {
        locationSnapshotService = mock(LocationSnapshotService.class);
        routeEtaService = mock(RouteEtaService.class);
        trackingScopeService = mock(TrackingScopeService.class);
        LocationSnapshotController controller = new LocationSnapshotController(locationSnapshotService, routeEtaService, trackingScopeService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void locationsForOperationPlanSucceedsWhenAllowed() throws Exception {
        UUID planId = UUID.randomUUID();
        Authentication auth = TelemetryTestFactory.authWithRole("TOUR_MANAGER");
        when(trackingScopeService.canViewOperationPlanLocations(any(), eq(planId))).thenReturn(true);
        when(trackingScopeService.visibleVehicleAssignmentIds(any(), eq(planId)))
                .thenReturn(java.util.Set.of());
        when(locationSnapshotService.locationsForOperationPlan(eq(planId), any(), any())).thenReturn(List.of(
                new TrackerLocationDto(UUID.randomUUID(), AssignmentTargetType.VEHICLE, UUID.randomUUID(), UUID.randomUUID(),
                        new BigDecimal("21.0"), new BigDecimal("105.8"), new BigDecimal("5.0"),
                        TrackerState.ACTIVE, 90, 95, "GPS", Instant.now(), 5L, true)
        ));

        mockMvc.perform(get("/api/v1/tracking/locations")
                        .param("operationPlanId", planId.toString())
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].sourceType").value("GPS"));
    }

    @Test
    void locationForAssignmentSucceedsWhenAllowed() throws Exception {
        UUID planId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        Authentication auth = TelemetryTestFactory.authWithRole("TOUR_MANAGER");
        when(trackingScopeService.canViewVehicleLocation(any(), eq(planId), eq(assignmentId))).thenReturn(true);
        when(locationSnapshotService.locationForAssignment(eq(assignmentId), any())).thenReturn(Optional.of(
                new TrackerLocationDto(assignmentId, AssignmentTargetType.VEHICLE, UUID.randomUUID(), UUID.randomUUID(),
                        new BigDecimal("21.0"), new BigDecimal("105.8"), new BigDecimal("5.0"),
                        TrackerState.ACTIVE, 90, 95, "GPS", Instant.now(), 5L, true)
        ));

        mockMvc.perform(get("/api/v1/tracking/locations/{assignmentId}", assignmentId)
                        .param("operationPlanId", planId.toString())
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.sourceType").value("GPS"));
    }
}
