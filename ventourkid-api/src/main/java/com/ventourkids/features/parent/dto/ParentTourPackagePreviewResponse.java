package com.ventourkids.features.parent.dto;

import com.ventourkids.integration.map4d.Map4dRouteResponse;

import java.util.List;
import java.util.UUID;

/** Tour package information available after the parent's roster phone is verified. */
public record ParentTourPackagePreviewResponse(
        UUID tourPackageId,
        String tourName,
        List<Destination> destinations,
        Map4dRouteResponse route) {

    public record Destination(String name, double latitude, double longitude) {
    }
}
