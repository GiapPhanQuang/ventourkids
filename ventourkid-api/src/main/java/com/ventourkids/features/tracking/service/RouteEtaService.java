package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.RouteEtaDto;
import com.ventourkids.integration.map4d.Map4dClient;
import com.ventourkids.integration.map4d.Map4dRouteResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RouteEtaService {
    private static final long CACHE_TTL_MS = 30_000L;

    private final Map4dClient map4dClient;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public RouteEtaService(Map4dClient map4dClient) {
        this.map4dClient = map4dClient;
    }

    public RouteEtaDto routeEta(
            BigDecimal originLatitude,
            BigDecimal originLongitude,
            BigDecimal destinationLatitude,
            BigDecimal destinationLongitude) {
        if (originLatitude == null || originLongitude == null
                || destinationLatitude == null || destinationLongitude == null) {
            return new RouteEtaDto(null, null, "ETA unavailable", true);
        }
        String cacheKey = round(originLatitude) + "|" + round(originLongitude) + "|"
                + round(destinationLatitude) + "|" + round(destinationLongitude);
        CacheEntry cached = cache.get(cacheKey);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.cachedAtMs() < CACHE_TTL_MS) {
            return cached.value();
        }

        RouteEtaDto computed = compute(originLatitude, originLongitude, destinationLatitude, destinationLongitude);
        cache.put(cacheKey, new CacheEntry(computed, now));
        return computed;
    }

    private RouteEtaDto compute(
            BigDecimal originLatitude,
            BigDecimal originLongitude,
            BigDecimal destinationLatitude,
            BigDecimal destinationLongitude) {
        try {
            Map4dRouteResponse response = map4dClient.route(List.of(
                    new Map4dRouteResponse.Stop("Current location",
                            originLatitude.doubleValue(), originLongitude.doubleValue()),
                    new Map4dRouteResponse.Stop("Next checkpoint",
                            destinationLatitude.doubleValue(), destinationLongitude.doubleValue())));
            if (response.routes() == null || response.routes().isEmpty()) {
                return new RouteEtaDto(null, null, "ETA unavailable", true);
            }
            Map4dRouteResponse.Route route = response.routes().get(0);
            Integer distance = route.distanceMeters() == null ? null : (int) Math.round(route.distanceMeters());
            Integer duration = route.durationSeconds() == null ? null : (int) Math.round(route.durationSeconds());
            return new RouteEtaDto(distance, duration,
                    duration == null ? null : Math.max(1, (int) Math.ceil(duration / 60D)) + " min", false);
        } catch (RuntimeException exception) {
            return new RouteEtaDto(null, null, "ETA unavailable", true);
        }
    }

    private String round(BigDecimal value) {
        return value.setScale(4, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private record CacheEntry(RouteEtaDto value, long cachedAtMs) {}
}
