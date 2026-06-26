package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.RestTelemetryRequest;
import com.ventourkids.features.tracking.dto.TelemetryIngestionResponse;
import com.ventourkids.features.tracking.service.TelemetryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tracking")
public class TelemetryController {
    private final TelemetryService telemetryService;

    public TelemetryController(TelemetryService telemetryService) {
        this.telemetryService = telemetryService;
    }

    @PostMapping("/device-telemetry")
    public ResponseEntity<ApiResponse<TelemetryIngestionResponse>> ingest(@Valid @RequestBody RestTelemetryRequest request) {
        TelemetryIngestionResponse response = telemetryService.ingestFromRest(request);
        return ResponseEntity
                .status(HttpStatus.ACCEPTED)
                .body(ApiResponse.success("Telemetry accepted", response));
    }
}
