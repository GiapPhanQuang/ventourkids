package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.RouteEtaDto;
import com.ventourkids.integration.map4d.Map4dClient;
import com.ventourkids.integration.map4d.Map4dRouteResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RouteEtaServiceTest {

    private final Map4dClient map4dClient = mock(Map4dClient.class);
    private final RouteEtaService routeEtaService = new RouteEtaService(map4dClient);

    @Test
    void returnsMap4dEtaForTheNextCheckpoint() {
        when(map4dClient.route(anyList())).thenReturn(new Map4dRouteResponse(
                List.of(),
                List.of(new Map4dRouteResponse.Route(List.of(), 1_245.7D, 301.2D))));

        RouteEtaDto result = routeEtaService.routeEta(
                new BigDecimal("21.028511"),
                new BigDecimal("105.804817"),
                new BigDecimal("21.030000"),
                new BigDecimal("105.810000"));

        assertThat(result.distanceMeters()).isEqualTo(1_246);
        assertThat(result.durationSeconds()).isEqualTo(301);
        assertThat(result.etaLabel()).isEqualTo("6 min");
        assertThat(result.degraded()).isFalse();
    }

    @Test
    void returnsDegradedEtaWhenMap4dIsUnavailable() {
        when(map4dClient.route(anyList())).thenThrow(new IllegalStateException("Map4D unavailable"));

        RouteEtaDto result = routeEtaService.routeEta(
                new BigDecimal("21.028511"),
                new BigDecimal("105.804817"),
                new BigDecimal("21.030000"),
                new BigDecimal("105.810000"));

        assertThat(result.distanceMeters()).isNull();
        assertThat(result.durationSeconds()).isNull();
        assertThat(result.etaLabel()).isEqualTo("ETA unavailable");
        assertThat(result.degraded()).isTrue();
    }
}
