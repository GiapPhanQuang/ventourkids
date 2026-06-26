package com.ventourkids.features.tracking.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ventourkids.features.tracking.dto.TelemetryIngestionResponse;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.service.TelemetryService;
import com.ventourkids.features.tracking.testutil.TelemetryTestFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TelemetryControllerTest {
    private MockMvc mockMvc;
    private ObjectMapper objectMapper;
    private TelemetryService telemetryService;

    @BeforeEach
    void setUp() {
        telemetryService = mock(TelemetryService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new TelemetryController(telemetryService))
                .setValidator(validator)
                .build();
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    @Test
    void acceptsDeviceTelemetryEndpoint() throws Exception {
        when(telemetryService.ingestFromRest(any())).thenReturn(new TelemetryIngestionResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                TrackerState.ACTIVE,
                Instant.parse("2026-06-25T10:31:00Z")));

        mockMvc.perform(post("/api/v1/tracking/device-telemetry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(TelemetryTestFactory.validRequest())))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.trackerState").value("ACTIVE"));
    }

    @Test
    void rejectsInvalidTelemetryPayloadBeforeService() throws Exception {
        String invalidLatitudeJson = """
                {
                  "deviceCode":"VTK-GPS-TEST-001",
                  "eventId":"b7f0d9d0-4f8f-4a10-8b8b-7de3c74c9d21",
                  "sequenceNo":1024,
                  "nonce":"random-nonce",
                  "signature":"base64-hmac-sha256",
                  "latitude":100.0,
                  "longitude":105.804817,
                  "accuracyMeters":5.0,
                  "sourceType":"GPS",
                  "batteryLevel":85,
                  "signalQuality":90,
                  "recordedAt":"2026-06-25T10:30:00Z"
                }
                """;

        mockMvc.perform(post("/api/v1/tracking/device-telemetry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidLatitudeJson))
                .andExpect(status().isBadRequest());
    }
}
