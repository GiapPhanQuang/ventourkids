package com.ventourkids.management.operationplan.dto;

import java.util.UUID;

/** tourGuideProfileId=null → bỏ gán HDV khỏi nhóm. Gán mới validate registry ACTIVE (R1) ở service. */
public class AssignGroupGuideRequest {
    private UUID tourGuideProfileId;

    public UUID getTourGuideProfileId() {
        return tourGuideProfileId;
    }

    public void setTourGuideProfileId(UUID tourGuideProfileId) {
        this.tourGuideProfileId = tourGuideProfileId;
    }
}
