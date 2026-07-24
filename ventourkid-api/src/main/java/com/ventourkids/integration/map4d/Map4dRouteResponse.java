package com.ventourkids.integration.map4d;

import java.util.List;

/** A provider-neutral route shape that can be drawn by the web map. */
public record Map4dRouteResponse(
        List<Stop> stops,
        List<Route> routes) {

    public record Stop(String name, double latitude, double longitude) {
    }

    public record Route(
            List<Coordinate> path,
            Double distanceMeters,
            Double durationSeconds) {
    }

    public record Coordinate(double latitude, double longitude) {
    }
}
