package com.ventourkids.management.operationplan.dto;

import java.util.UUID;

/**
 * Atomic tour-guide placement on a vehicle slot.
 * Provide exactly one of {@code accompanyingId} or {@code registryGuideId}.
 */
public class PlaceVehicleGuideRequest {
    private UUID accompanyingId;
    private UUID registryGuideId;

    public UUID getAccompanyingId() {
        return accompanyingId;
    }

    public void setAccompanyingId(UUID accompanyingId) {
        this.accompanyingId = accompanyingId;
    }

    public UUID getRegistryGuideId() {
        return registryGuideId;
    }

    public void setRegistryGuideId(UUID registryGuideId) {
        this.registryGuideId = registryGuideId;
    }
}
