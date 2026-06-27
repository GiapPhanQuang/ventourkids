package com.ventourkids.features.tracking.adapter;

import com.ventourkids.features.tracking.dto.GeocodingResult;
import com.ventourkids.features.tracking.dto.RouteResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class TrackAsiaAdapterTest {

    private final TrackAsiaAdapter adapter = new TrackAsiaAdapter();

    @Test
    void reverseGeocodeReturnsUnavailableWhenTrackAsiaIsNotConfigured() {
        GeocodingResult result = adapter.reverseGeocode(
                new BigDecimal("21.028511"),
                new BigDecimal("105.804817"));

        assertThat(result.success()).isFalse();
        assertThat(result.provider()).isEqualTo("TrackAsia");
        assertThat(result.errorMessage()).contains("not configured");
    }

    @Test
    void routeReturnsUnavailableWhenTrackAsiaIsNotConfigured() {
        RouteResult result = adapter.calculateRoute(
                new BigDecimal("21.028511"),
                new BigDecimal("105.804817"),
                new BigDecimal("21.030000"),
                new BigDecimal("105.810000"));

        assertThat(result.success()).isFalse();
        assertThat(result.provider()).isEqualTo("TrackAsia");
        assertThat(result.errorMessage()).contains("not configured");
    }
}
