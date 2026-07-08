package com.ventourkids.features.tracking.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.DeviceCredentialProvisioningDto;
import com.ventourkids.features.tracking.dto.DeviceProvisioningResponse;
import com.ventourkids.features.tracking.dto.GpsDeviceDto;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.service.DeviceRegistryService;
import com.ventourkids.features.tracking.service.TrackerAssignmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TrackingDeviceAdminControllerTest {
    private MockMvc mockMvc;
    private ObjectMapper objectMapper;
    private DeviceRegistryService deviceRegistryService;

    @BeforeEach
    void setUp() {
        deviceRegistryService = mock(DeviceRegistryService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new TrackingDeviceAdminController(deviceRegistryService, mock(TrackerAssignmentService.class)))
                .setValidator(validator)
                .build();
        objectMapper = new ObjectMapper();
    }

    @Test
    void registerDeviceReturnsGeneratedProvisioningSecret() throws Exception {
        when(deviceRegistryService.register(any())).thenReturn(provisioningResponse("VTK-GPS-001", "generated-secret"));

        mockMvc.perform(post("/api/v1/tracking/devices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("deviceCode", "VTK-GPS-001"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.device.deviceCode").value("VTK-GPS-001"))
                .andExpect(jsonPath("$.data.provisioning.secret").value("generated-secret"));
    }

    @Test
    void rotateDeviceCredentialDoesNotRequireRequestBody() throws Exception {
        when(deviceRegistryService.rotateCredential("VTK-GPS-001")).thenReturn(provisioningResponse("VTK-GPS-001", "rotated-secret"));

        mockMvc.perform(patch("/api/v1/tracking/devices/{deviceCode}/credential", "VTK-GPS-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.provisioning.secret").value("rotated-secret"));
    }

    @Test
    void getDeviceDoesNotReturnProvisioningSecret() throws Exception {
        when(deviceRegistryService.getByDeviceCode("VTK-GPS-001")).thenReturn(new GpsDeviceDto(
                UUID.randomUUID(),
                "VTK-GPS-001",
                "gps-device-cred:test",
                DeviceCredentialStatus.ACTIVE,
                TrackerState.UNASSIGNED,
                null,
                null));

        mockMvc.perform(get("/api/v1/tracking/devices/{deviceCode}", "VTK-GPS-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.deviceCode").value("VTK-GPS-001"))
                .andExpect(jsonPath("$.data.provisioning").doesNotExist())
                .andExpect(jsonPath("$.data.secret").doesNotExist());
    }

    private DeviceProvisioningResponse provisioningResponse(String deviceCode, String secret) {
        return new DeviceProvisioningResponse(
                new GpsDeviceDto(
                        UUID.randomUUID(),
                        deviceCode,
                        "gps-device-cred:test",
                        DeviceCredentialStatus.ACTIVE,
                        TrackerState.UNASSIGNED,
                        null,
                        null),
                new DeviceCredentialProvisioningDto(
                        "gps-device-cred:test",
                        secret,
                        "ventourkids/tracking/devices/" + deviceCode + "/telemetry"));
    }
}
