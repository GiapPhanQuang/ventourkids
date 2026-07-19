package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.config.TrackingIngestionProperties;
import com.ventourkids.features.tracking.dto.RestTelemetryRequest;
import com.ventourkids.features.tracking.dto.TelemetryBatchRequest;
import com.ventourkids.features.tracking.dto.TelemetryBatchResponse;
import com.ventourkids.features.tracking.dto.TelemetryIngestionResponse;
import com.ventourkids.features.tracking.service.TelemetryRateLimitService;
import com.ventourkids.features.tracking.service.TelemetryService;
import com.ventourkids.features.tracking.service.TrackingErrorCodes;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/tracking")
public class TelemetryController {
    private final TelemetryService telemetryService;
    private final TelemetryRateLimitService rateLimitService;
    private final TrackingIngestionProperties properties;

    @Autowired
    public TelemetryController(
            TelemetryService telemetryService,
            TelemetryRateLimitService rateLimitService,
            TrackingIngestionProperties properties) {
        this.telemetryService = telemetryService;
        this.rateLimitService = rateLimitService;
        this.properties = properties;
    }

    public TelemetryController(TelemetryService telemetryService) {
        this(telemetryService, null, new TrackingIngestionProperties());
    }

    @PostMapping("/device-telemetry")
    public ResponseEntity<ApiResponse<TelemetryIngestionResponse>> ingestLegacy(
            @Valid @RequestBody RestTelemetryRequest request) {
        TelemetryIngestionResponse response = telemetryService.ingestFromRest(request);
        return ResponseEntity.ok(ApiResponse.success("Telemetry accepted", response));
    }

    @PostMapping("/telemetry")
    public ResponseEntity<ApiResponse<TelemetryIngestionResponse>> ingest(
            @Valid @RequestBody RestTelemetryRequest request,
            HttpServletRequest httpRequest) {
        ensurePayloadSize(httpRequest, properties.getMaxPayloadSizeBytes());
        if (rateLimitService != null) {
            rateLimitService.checkLive(request.deviceCode(), clientIp(httpRequest));
        }
        TelemetryIngestionResponse response = telemetryService.ingestFromRest(
                request, clientIp(httpRequest), httpRequest.getHeader("User-Agent"));
        return ResponseEntity.ok(ApiResponse.success("Telemetry accepted", response));
    }

    @PostMapping("/telemetry/batch")
    public ResponseEntity<ApiResponse<TelemetryBatchResponse>> ingestBatch(
            @Valid @RequestBody TelemetryBatchRequest batch,
            HttpServletRequest httpRequest) {
        ensurePayloadSize(httpRequest, properties.getMaxBatchPayloadSizeBytes());
        if (batch.events().size() > properties.getMaxBatchEvents()) {
            throw payloadTooLarge();
        }
        String ipAddress = clientIp(httpRequest);
        String firstDevice = batch.events().get(0).deviceCode();
        if (batch.events().stream().anyMatch(event -> !firstDevice.equals(event.deviceCode()))) {
            throw new AppException(
                    TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "A telemetry batch may contain only one device",
                    HttpStatus.BAD_REQUEST);
        }
        if (rateLimitService != null) {
            rateLimitService.checkBatch(firstDevice, ipAddress);
        }

        List<TelemetryBatchResponse.Item> items = new ArrayList<>();
        int accepted = 0;
        for (RestTelemetryRequest event : batch.events()) {
            try {
                TelemetryIngestionResponse result = telemetryService.ingestFromRest(
                        event, ipAddress, httpRequest.getHeader("User-Agent"));
                accepted++;
                items.add(new TelemetryBatchResponse.Item(
                        event.eventId(), "ACCEPTED", result.telemetryId(), null, null));
            } catch (AppException exception) {
                items.add(new TelemetryBatchResponse.Item(
                        event.eventId(), "REJECTED", null, exception.getCode(), exception.getMessage()));
            }
        }
        TelemetryBatchResponse response = new TelemetryBatchResponse(
                accepted, batch.events().size() - accepted, List.copyOf(items));
        return ResponseEntity.ok(ApiResponse.success("Telemetry batch processed", response));
    }

    private void ensurePayloadSize(HttpServletRequest request, int maxBytes) {
        long contentLength = request.getContentLengthLong();
        if (contentLength > maxBytes) {
            throw payloadTooLarge();
        }
    }

    private AppException payloadTooLarge() {
        return new AppException(
                TrackingErrorCodes.TELEMETRY_PAYLOAD_TOO_LARGE,
                "Telemetry payload is too large",
                HttpStatus.PAYLOAD_TOO_LARGE);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",", 2)[0].trim();
        }
        return request.getRemoteAddr();
    }
}
