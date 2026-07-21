package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryBatchRequest;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestRequest;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestResponse;
import com.ventourkids.features.tracking.service.TelemetryIngestService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/tracking")
@RequiredArgsConstructor
public class TelemetryController {

    private final TelemetryIngestService telemetryIngestService;

    @PostMapping("/telemetry")
    public ApiResponse<TelemetryIngestResponse> ingestTelemetry(@RequestBody TelemetryIngestRequest request) {
        return ApiResponse.success("Telemetry ingested", telemetryIngestService.ingestTelemetry(request));
    }

    @PostMapping("/telemetry/batch")
    public ApiResponse<List<TelemetryIngestResponse>> ingestBatch(@RequestBody TelemetryBatchRequest request) {
        List<TelemetryIngestResponse> responses = new ArrayList<>();
        if (request.getEvents() != null) {
            for (TelemetryIngestRequest event : request.getEvents()) {
                responses.add(telemetryIngestService.ingestTelemetry(event));
            }
        }
        return ApiResponse.success("Telemetry batch ingested", responses);
    }

    @PostMapping("/device-telemetry")
    public ApiResponse<TelemetryIngestResponse> ingestLegacy(@RequestBody TelemetryIngestRequest request) {
        return ingestTelemetry(request);
    }
}
