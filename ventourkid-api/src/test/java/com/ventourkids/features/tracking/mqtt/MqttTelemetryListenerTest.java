package com.ventourkids.features.tracking.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestRequest;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.service.TelemetryIngestService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MqttTelemetryListenerTest {

    @Mock private TelemetryIngestService telemetryIngestService;
    @Mock private GpsDeviceCredentialRepository credentialRepository;
    @Mock private GpsDeviceRepository deviceRepository;

    @Test
    void resolvesDeviceCodeFromMqttUsernameBeforeIngesting() {
        UUID deviceId = UUID.randomUUID();
        GpsDeviceCredential credential = GpsDeviceCredential.builder()
                .deviceId(deviceId).credentialRef("cred-1").mqttUsername("device_vtk-0001").build();
        GpsDevice device = GpsDevice.builder().id(deviceId).deviceCode("VTK-0001").build();
        when(credentialRepository.findByMqttUsernameAndStatus("device_vtk-0001", "ACTIVE"))
                .thenReturn(Optional.of(credential));
        when(deviceRepository.findById(deviceId)).thenReturn(Optional.of(device));

        listener().handleMessage("ventourkids/v1/devices/device_vtk-0001/telemetry",
                "{\"deviceCode\":\"VTK-0001\",\"eventType\":\"HEARTBEAT\"}");

        ArgumentCaptor<TelemetryIngestRequest> request = ArgumentCaptor.forClass(TelemetryIngestRequest.class);
        verify(telemetryIngestService).ingestTelemetry(request.capture());
        assertThat(request.getValue().getDeviceCode()).isEqualTo("VTK-0001");
        assertThat(request.getValue().getIngestionSource()).isEqualTo("MQTT");
    }

    @Test
    void rejectsPayloadThatClaimsAnotherDeviceCode() {
        UUID deviceId = UUID.randomUUID();
        GpsDeviceCredential credential = GpsDeviceCredential.builder()
                .deviceId(deviceId).credentialRef("cred-1").mqttUsername("device_vtk-0001").build();
        GpsDevice device = GpsDevice.builder().id(deviceId).deviceCode("VTK-0001").build();
        when(credentialRepository.findByMqttUsernameAndStatus("device_vtk-0001", "ACTIVE"))
                .thenReturn(Optional.of(credential));
        when(deviceRepository.findById(deviceId)).thenReturn(Optional.of(device));

        listener().handleMessage("ventourkids/v1/devices/device_vtk-0001/telemetry",
                "{\"deviceCode\":\"VTK-9999\",\"eventType\":\"HEARTBEAT\"}");

        verify(telemetryIngestService, never()).ingestTelemetry(org.mockito.ArgumentMatchers.any());
    }

    private MqttTelemetryListener listener() {
        return new MqttTelemetryListener(telemetryIngestService, new ObjectMapper(), credentialRepository, deviceRepository);
    }
}
