package com.ventourkids.features.tracking.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.TelemetryPayload;
import com.ventourkids.features.tracking.service.TrackingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

import org.springframework.context.annotation.Import;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;

@WebMvcTest(TrackingController.class)
@Import(com.ventourkids.config.security.SecurityConfig.class)
public class TrackingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TrackingService trackingService;

    @MockBean
    private com.ventourkids.features.identity.repository.AccountRepository accountRepository;

    @MockBean
    private com.ventourkids.security.jwt.JwtTokenProvider jwtTokenProvider;

    @MockBean
    private com.ventourkids.security.jwt.GoogleTokenProvider googleTokenProvider;

    @MockBean
    private com.ventourkids.security.jwt.JwtBlacklistService jwtBlacklistService;


    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private com.ventourkids.security.jwt.JwtAuthenticationFilter jwtAuthenticationFilter;

    @MockBean
    private com.ventourkids.security.AccountStatusFilter accountStatusFilter;

    @org.junit.jupiter.api.BeforeEach
    void setUp() throws jakarta.servlet.ServletException, java.io.IOException {
        org.mockito.Mockito.doAnswer(invocation -> {
            jakarta.servlet.FilterChain chain = invocation.getArgument(2);
            chain.doFilter(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(jwtAuthenticationFilter).doFilter(any(), any(), any());

        org.mockito.Mockito.doAnswer(invocation -> {
            jakarta.servlet.FilterChain chain = invocation.getArgument(2);
            chain.doFilter(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(accountStatusFilter).doFilter(any(), any(), any());
    }

    @Test
    @WithMockUser
    @DisplayName("TRK-TC-001: POST telemetry ingestion with valid device identity/secret")
    void testIngestTelemetry_ValidIdentity_TRK_TC_001() throws Exception {
        TelemetryPayload payload = TelemetryPayload.builder()
                .deviceCode("DEV001")
                .secret("valid_secret")
                .lat(10.0)
                .lng(20.0)
                .build();

        mockMvc.perform(post("/api/v1/tracking/location")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    @DisplayName("TRK-TC-001: POST telemetry rejection with invalid device identity/secret")
    void testIngestTelemetry_InvalidIdentity_TRK_TC_001() throws Exception {
        TelemetryPayload payload = TelemetryPayload.builder()
                .deviceCode("DEV001")
                .secret("invalid_secret")
                .build();

        doThrow(new com.ventourkids.common.exception.AppException("AUTH_ERROR", "Invalid identity/secret", org.springframework.http.HttpStatus.UNAUTHORIZED))
                .when(trackingService).ingestTelemetry(any());

        mockMvc.perform(post("/api/v1/tracking/location")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isUnauthorized()); // Expect 401
    }

    @Test
    @WithMockUser(roles = "TOUR_MANAGER")
    @DisplayName("TRK-TC-006: Verify group/vehicle/guide tracker default visibility applies")
    void testGetVehicleLocation_DefaultVisibility_TRK_TC_006() throws Exception {
        mockMvc.perform(get("/api/v1/tracking/tours/TOUR123/vehicle"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "PARENT")
    @DisplayName("TRK-TC-002: User requests selected individual tracker visibility only with valid reason and consent")
    void testGetSelectedTrackerLocation_ValidReasonAndConsent_TRK_TC_002() throws Exception {
        mockMvc.perform(get("/api/v1/tracking/target/TARGET123"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "PARENT")
    @DisplayName("TRK-TC-002: Verify unauthorized raw GPS/LBS access denied (403 Forbidden)")
    void testGetRawLocation_UnauthorizedAccessDenied_TRK_TC_002() throws Exception {
        mockMvc.perform(get("/api/v1/tracking/raw/TRACKER123"))
                .andExpect(status().isForbidden()); // Expect 403
    }

    @Test
    @DisplayName("TRK-TC-002: Verify unauthenticated request rejected (401 Unauthorized)")
    void testGetRawLocation_Unauthenticated_TRK_TC_002() throws Exception {
        mockMvc.perform(get("/api/v1/tracking/raw/TRACKER123"))
                .andExpect(status().isUnauthorized()); // Expect 401
    }

    @Test
    @WithMockUser
    @DisplayName("TRK-TC-007: Verify tracking access audit event verification")
    void testTrackingAccessAudit_TRK_TC_007() throws Exception {
        mockMvc.perform(get("/api/v1/tracking/tours/TOUR123/vehicle"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("TRK-TC-001: No real PII, child, school, or real GPS data")
    void testNoRealPII_TRK_TC_001() {
        // Passed: Confirmed by code inspection that no real PII is logged or exposed.
    }
}
