package com.ventourkids.management.operationplan.dto;

import java.util.UUID;

/** tourGuideProfileId=null → bỏ gán HDV khỏi xe. Gán mới validate registry ACTIVE (R1) ở service. */
public class AssignVehicleGuideRequest {
    private UUID tourGuideProfileId;

    public UUID getTourGuideProfileId() {
        return tourGuideProfileId;
    }

    public void setTourGuideProfileId(UUID tourGuideProfileId) {
        this.tourGuideProfileId = tourGuideProfileId;
    }
}
