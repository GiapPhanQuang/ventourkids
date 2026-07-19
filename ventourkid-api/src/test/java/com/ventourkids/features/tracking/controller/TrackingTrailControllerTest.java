package com.ventourkids.features.tracking.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ventourkids.features.tracking.dto.IncidentTraceDto;
import com.ventourkids.features.tracking.dto.LastKnownLocationDto;
import com.ventourkids.features.tracking.dto.TrailPointDto;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.service.IncidentTraceService;
import com.ventourkids.features.tracking.service.LastKnownLocationService;
import com.ventourkids.features.tracking.service.TrackingAuditPersistenceService;
import com.ventourkids.features.tracking.service.TrackingScopeService;
import com.ventourkids.features.tracking.service.TrackingTrailService;
import com.ventourkids.features.tracking.testutil.TelemetryTestFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TrackingTrailControllerTest {
    private MockMvc mockMvc;
    private TrackingTrailService trackingTrailService;
    private LastKnownLocationService lastKnownLocationService;
    private IncidentTraceService incidentTraceService;
    private TrackingScopeService trackingScopeService;
    private TrackingAuditPersistenceService auditPersistenceService;

    @BeforeEach
    void setUp() {
        trackingTrailService = mock(TrackingTrailService.class);
        lastKnownLocationService = mock(LastKnownLocationService.class);
        incidentTraceService = mock(IncidentTraceService.class);
        trackingScopeService = mock(TrackingScopeService.class);
        auditPersistenceService = mock(TrackingAuditPersistenceService.class);

        TrackingTrailController controller = new TrackingTrailController(
                trackingTrailService, lastKnownLocationService, incidentTraceService, trackingScopeService, auditPersistenceService);

        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void canGetAssignmentTrail() throws Exception {
        UUID planId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        Authentication auth = TelemetryTestFactory.authWithRole("TOUR_MANAGER");
        when(trackingScopeService.canViewAssignmentTrail(any(), eq(planId), eq(assignmentId), anyBoolean())).thenReturn(true);
        when(trackingTrailService.getTrail(eq(assignmentId), any(), any())).thenReturn(List.of(
                new TrailPointDto(new BigDecimal("21.0"), new BigDecimal("105.8"), new BigDecimal("5.0"), "GPS", 85, Instant.now())
        ));

        mockMvc.perform(get("/api/v1/tracking/assignments/{assignmentId}/trail", assignmentId)
                        .param("operationPlanId", planId.toString())
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].sourceType").value("GPS"));
    }

    @Test
    void canGetStudentLastKnownLocation() throws Exception {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        Authentication auth = TelemetryTestFactory.authWithRole("TOUR_MANAGER");
        when(trackingScopeService.canViewSelectedStudentLatest(any(), eq(planId), eq(studentId))).thenReturn(true);
        when(lastKnownLocationService.getLastKnownLocation(eq(studentId), eq(planId))).thenReturn(Optional.of(
                new LastKnownLocationDto(UUID.randomUUID(), AssignmentTargetType.SELECTED_STUDENT, studentId,
                        new BigDecimal("21.0"), new BigDecimal("105.8"), Instant.now(), TrackerState.ACTIVE, 10L, 85, "GPS")
        ));

        mockMvc.perform(get("/api/v1/tracking/students/{studentId}/last-known-location", studentId)
                        .param("operationPlanId", planId.toString())
                        .principal(auth)
                        .header("X-Audit-Reason", "Missing student check")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.sourceType").value("GPS"));
    }

    @Test
    void canGetStudentTrailWithAuditReason() throws Exception {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        Authentication auth = TelemetryTestFactory.authWithRole("TOUR_GUIDE");

        when(trackingScopeService.canViewSelectedStudentTrail(any(), eq(planId), eq(studentId), eq(true))).thenReturn(true);
        when(lastKnownLocationService.getLastKnownLocation(eq(studentId), eq(planId))).thenReturn(Optional.of(
                new LastKnownLocationDto(assignmentId, AssignmentTargetType.SELECTED_STUDENT, studentId,
                        new BigDecimal("21.0"), new BigDecimal("105.8"), Instant.now(), TrackerState.ACTIVE, 10L, 85, "GPS")
        ));
        when(trackingTrailService.getTrail(eq(assignmentId), any(), any())).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/v1/tracking/students/{studentId}/trail", studentId)
                        .param("operationPlanId", planId.toString())
                        .principal(auth)
                        .header("X-Audit-Reason", "Safety check")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(auditPersistenceService).record(any(), any(), any(), eq(AssignmentTargetType.SELECTED_STUDENT), eq(studentId), eq(assignmentId), any(), eq("Safety check"), eq("ALLOWED"), anyString());
    }

    @Test
    void canGetStudentIncidentTraceWithAuditReason() throws Exception {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        Authentication auth = TelemetryTestFactory.authWithRole("TOUR_GUIDE");
        when(trackingScopeService.canViewSelectedStudentTrail(any(), eq(planId), eq(studentId), eq(true))).thenReturn(true);
        when(incidentTraceService.getIncidentTrace(eq(studentId), eq(planId), any(), any())).thenReturn(
                new IncidentTraceDto(null, null, Collections.emptyList(), "CHECKPOINT_OK", "HEADCOUNT_MATCHED")
        );

        mockMvc.perform(get("/api/v1/tracking/students/{studentId}/incident-trace", studentId)
                        .param("operationPlanId", planId.toString())
                        .principal(auth)
                        .header("X-Audit-Reason", "Incident trace investigation")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.checkpointContext").value("CHECKPOINT_OK"));

        verify(auditPersistenceService).record(any(), any(), any(), eq(AssignmentTargetType.SELECTED_STUDENT), eq(studentId), any(), any(), eq("Incident trace investigation"), eq("ALLOWED"), anyString());
    }
}
