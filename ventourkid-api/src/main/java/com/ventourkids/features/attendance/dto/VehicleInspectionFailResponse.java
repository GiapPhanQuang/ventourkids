package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record VehicleInspectionFailResponse(
        boolean failed,
        Instant failedAt,
        UUID failedBy,
        UUID planItemId,
        UUID operationVehicleId,
        Map<String, Boolean> checks,
        String reason,
        List<EvidencePhoto> evidencePhotos
) {
    public record EvidencePhoto(String checkKey, UUID documentId, String photoUrl) {
    }
}
