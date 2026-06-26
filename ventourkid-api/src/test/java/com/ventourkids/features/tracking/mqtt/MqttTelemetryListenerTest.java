package com.ventourkids.features.tracking.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ventourkids.features.tracking.service.TelemetryService;
import com.ventourkids.features.tracking.testutil.TelemetryTestFactory;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class MqttTelemetryListenerTest {
    private final TelemetryService telemetryService = mock(TelemetryService.class);
    private final MqttTelemetryListener listener = new MqttTelemetryListener(
            new ObjectMapper().registerModule(new JavaTimeModule()),
            telemetryService);

    @Test
    void parsesTrackingDeviceTopicAndDelegatesTelemetry() throws Exception {
        String topic = "ventourkids/tracking/devices/VTK-GPS-TEST-001/telemetry";
        String payload = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .writeValueAsString(TelemetryTestFactory.validRequest());

        listener.handleMessage(topic, payload);

        verify(telemetryService).ingestFromMqtt(any(), eq("VTK-GPS-TEST-001"));
    }

    @Test
    void discardsInvalidJsonWithoutDelegating() {
        listener.handleMessage(
                "ventourkids/tracking/devices/VTK-GPS-TEST-001/telemetry",
                "{not-json");

        verify(telemetryService, never()).ingestFromMqtt(any(), any());
    }
}
