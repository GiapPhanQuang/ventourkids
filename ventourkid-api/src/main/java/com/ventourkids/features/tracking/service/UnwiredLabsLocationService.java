package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.config.UnwiredLabsProperties;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UnwiredLabsLocationService {
    private final UnwiredLabsProperties properties;
    private final RestClient.Builder restClientBuilder;

    public Optional<Location> locate(TelemetryIngestRequest request) {
        if (!properties.enabled() || !StringUtils.hasText(properties.token()) || request.getCellMcc() == null
                || request.getCellMnc() == null || request.getCellTac() == null || request.getCellId() == null) return Optional.empty();
        try {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(properties.resolvedTimeoutSeconds() * 1000);
            factory.setReadTimeout(properties.resolvedTimeoutSeconds() * 1000);
            Map<String, Object> body = Map.of("token", properties.token(), "id", request.getDeviceCode(), "radio", "lte",
                    "mcc", request.getCellMcc(), "mnc", request.getCellMnc(),
                    "cells", List.of(Map.of("lac", request.getCellTac(), "cid", request.getCellId())));
            Map response = restClientBuilder.requestFactory(factory).build().post().uri(properties.baseUrl())
                    .body(body).retrieve().body(Map.class);
            if (response == null || !"ok".equalsIgnoreCase(String.valueOf(response.get("status")))) return Optional.empty();
            Object lat = response.get("lat"), lon = response.get("lon"), accuracy = response.get("accuracy");
            if (!(lat instanceof Number) || !(lon instanceof Number) || !(accuracy instanceof Number)) return Optional.empty();
            return Optional.of(new Location(BigDecimal.valueOf(((Number) lat).doubleValue()),
                    BigDecimal.valueOf(((Number) lon).doubleValue()), BigDecimal.valueOf(((Number) accuracy).doubleValue())));
        } catch (Exception exception) { log.warn("Unwired Labs lookup failed for device {}", request.getDeviceCode()); return Optional.empty(); }
    }
    public record Location(BigDecimal latitude, BigDecimal longitude, BigDecimal accuracyMeters) {}
}
