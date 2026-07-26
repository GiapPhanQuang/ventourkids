package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.RouteEtaDto;
import com.ventourkids.integration.map4d.Map4dClient;
import com.ventourkids.integration.map4d.Map4dRouteResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RouteEtaServiceTest {

    @Mock
    private Map4dClient map4dClient;

    @InjectMocks
    private RouteEtaService routeEtaService;

    @Test
    void routeEta_cachesSuccessfulMap4dResponse() {
        when(map4dClient.route(anyList())).thenReturn(new Map4dRouteResponse(
                List.of(),
                List.of(new Map4dRouteResponse.Route(List.of(), 1200D, 180D))));

        BigDecimal lat1 = new BigDecimal("10.7626");
        BigDecimal lng1 = new BigDecimal("106.6601");
        BigDecimal lat2 = new BigDecimal("10.8000");
        BigDecimal lng2 = new BigDecimal("106.7000");

        RouteEtaDto first = routeEtaService.routeEta(lat1, lng1, lat2, lng2);
        RouteEtaDto second = routeEtaService.routeEta(lat1, lng1, lat2, lng2);

        assertFalse(first.degraded());
        assertEquals(1200, first.distanceMeters());
        assertEquals(180, first.durationSeconds());
        assertEquals(first.summary(), second.summary());
        verify(map4dClient, times(1)).route(anyList());
    }

    @Test
    void routeEta_degradesWhenMap4dFails() {
        when(map4dClient.route(anyList())).thenThrow(new RuntimeException("down"));
        RouteEtaDto eta = routeEtaService.routeEta(
                new BigDecimal("10.7"), new BigDecimal("106.6"),
                new BigDecimal("10.8"), new BigDecimal("106.7"));
        assertTrue(eta.degraded());
        assertNull(eta.distanceMeters());
    }
}
