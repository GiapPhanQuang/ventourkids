package com.ventourkids.features.tracking.adapter;

import com.ventourkids.features.tracking.dto.GeocodingResult;
import com.ventourkids.features.tracking.dto.RouteResult;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class TrackAsiaAdapter {
    public GeocodingResult reverseGeocode(BigDecimal latitude, BigDecimal longitude) {
        return GeocodingResult.unavailable("TrackAsia integration is not configured");
    }

    public RouteResult calculateRoute(
            BigDecimal originLatitude,
            BigDecimal originLongitude,
            BigDecimal destinationLatitude,
            BigDecimal destinationLongitude) {
        return RouteResult.unavailable("TrackAsia integration is not configured");
    }
}
