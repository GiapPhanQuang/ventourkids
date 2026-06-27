package com.ventourkids.features.tracking.adapter;

import com.ventourkids.features.tracking.dto.GeocodingResult;
import com.ventourkids.features.tracking.dto.RouteResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

@Component
public class TrackAsiaAdapter {

    private static final String PROVIDER = "TrackAsia";
    private static final int MAX_ATTEMPTS = 3;

    @Value("${trackasia.enabled:false}")
    private boolean enabled;

    @Value("${trackasia.base-url:}")
    private String baseUrl;

    @Value("${trackasia.api-key:}")
    private String apiKey;

    @Value("${trackasia.timeout-millis:5000}")
    private int timeoutMillis;

    public GeocodingResult reverseGeocode(BigDecimal latitude, BigDecimal longitude) {
        if (!isConfigured()) {
            return GeocodingResult.unavailable("TrackAsia integration is not configured");
        }

        try {
            Map<?, ?> response = withRetry(() -> restClient()
                    .get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/geocode/reverse")
                            .queryParam("lat", latitude)
                            .queryParam("lng", longitude)
                            .queryParam("key", apiKey)
                            .build())
                    .retrieve()
                    .body(Map.class));
            return new GeocodingResult(true, formattedAddress(response), PROVIDER, null);
        } catch (RestClientException exception) {
            return GeocodingResult.unavailable("TrackAsia reverse geocoding unavailable");
        }
    }

    public RouteResult calculateRoute(
            BigDecimal originLat,
            BigDecimal originLng,
            BigDecimal destLat,
            BigDecimal destLng) {
        if (!isConfigured()) {
            return RouteResult.unavailable("TrackAsia integration is not configured");
        }

        try {
            Map<?, ?> response = withRetry(() -> restClient()
                    .get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/route")
                            .queryParam("originLat", originLat)
                            .queryParam("originLng", originLng)
                            .queryParam("destLat", destLat)
                            .queryParam("destLng", destLng)
                            .queryParam("key", apiKey)
                            .build())
                    .retrieve()
                    .body(Map.class));
            return new RouteResult(
                    true,
                    integerValue(response, "distanceMeters"),
                    integerValue(response, "durationSeconds"),
                    PROVIDER,
                    null);
        } catch (RestClientException exception) {
            return RouteResult.unavailable("TrackAsia route calculation unavailable");
        }
    }

    private boolean isConfigured() {
        return enabled && hasText(baseUrl) && hasText(apiKey);
    }

    private RestClient restClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofMillis(timeoutMillis);
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    private <T> T withRetry(TrackAsiaCall<T> call) {
        RestClientException lastException = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return call.execute();
            } catch (RestClientException exception) {
                lastException = exception;
            }
        }
        throw lastException;
    }

    private String formattedAddress(Map<?, ?> response) {
        Object address = value(response, "formattedAddress", "address", "display_name");
        return address == null ? null : address.toString();
    }

    private Integer integerValue(Map<?, ?> response, String key) {
        Object value = value(response, key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            return Integer.valueOf(text);
        }
        return null;
    }

    private Object value(Map<?, ?> response, String... keys) {
        if (response == null) {
            return null;
        }
        for (String key : keys) {
            if (response.containsKey(key)) {
                return response.get(key);
            }
        }
        return null;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    @FunctionalInterface
    private interface TrackAsiaCall<T> {
        T execute();
    }
}
