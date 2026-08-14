package com.ventourkids.integration.map4d;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class Map4dPropertiesTest {

    @Test
    void resolvedBaseUrl_usesMap4dRouteEndpointByDefault() {
        Map4dProperties properties = new Map4dProperties(null, null, null, null, null, null);

        assertEquals("https://api.map4d.vn/sdk", properties.resolvedBaseUrl());
    }

    @Test
    void resolvedBaseUrl_stripsTrailingSlash() {
        Map4dProperties properties = new Map4dProperties(null, "https://api.map4d.vn/sdk/", null, null, null, null);

        assertEquals("https://api.map4d.vn/sdk", properties.resolvedBaseUrl());
    }

    @Test
    void routeMetricValue_readsMap4dMetricValue() throws Exception {
        Map4dClient client = new Map4dClient(
                new Map4dProperties(null, null, null, null, null, null),
                org.springframework.web.client.RestClient.builder(),
                new com.fasterxml.jackson.databind.ObjectMapper());
        Method method = Map4dClient.class.getDeclaredMethod("routeMetricValue", Object.class);
        method.setAccessible(true);

        assertEquals(546D, method.invoke(client, Map.of("text", "9 phút 6 giây", "value", 546)));
    }

    @Test
    void normalizeRoute_readsMap4dDistanceAndDurationValueObjects() throws Exception {
        Map4dClient client = new Map4dClient(
                new Map4dProperties(null, null, null, null, null, null),
                org.springframework.web.client.RestClient.builder(),
                new com.fasterxml.jackson.databind.ObjectMapper());
        Method method = Map4dClient.class.getDeclaredMethod("normalizeRoute", Map.class, List.class);
        method.setAccessible(true);

        @SuppressWarnings("unchecked")
        Map4dRouteResponse result = (Map4dRouteResponse) method.invoke(client, Map.of(
                "code", "ok",
                "result", Map.of("routes", List.of(Map.of(
                        "distance", Map.of("text", "6km", "value", 5999.69),
                        "duration", Map.of("text", "9 phút 6 giây", "value", 546),
                        "overviewPolyline", "_p~iF~ps|U_ulLnnqC")))), List.of());

        assertEquals(5999.69D, result.routes().get(0).distanceMeters());
        assertEquals(546D, result.routes().get(0).durationSeconds());
    }
}
