package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.adapter.TrackAsiaAdapter;
import com.ventourkids.features.tracking.dto.RouteEtaDto;
import com.ventourkids.features.tracking.dto.RouteResult;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class RouteEtaService {
    private final TrackAsiaAdapter trackAsiaAdapter;

    public RouteEtaService(TrackAsiaAdapter trackAsiaAdapter) {
        this.trackAsiaAdapter = trackAsiaAdapter;
    }

    public RouteEtaDto routeEta(
            BigDecimal originLatitude,
            BigDecimal originLongitude,
            BigDecimal destinationLatitude,
            BigDecimal destinationLongitude) {
        RouteResult route = trackAsiaAdapter.calculateRoute(
                originLatitude,
                originLongitude,
                destinationLatitude,
                destinationLongitude);
        if (!route.success()) {
            return new RouteEtaDto(null, null, "Location only", true);
        }
        return new RouteEtaDto(
                route.distanceMeters(),
                route.durationSeconds(),
                route.durationSeconds() == null ? null : route.durationSeconds() / 60 + " min",
                false);
    }
}
