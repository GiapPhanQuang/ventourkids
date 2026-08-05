package com.ventourkids.features.facevector.dto;

import java.util.UUID;

/** Student who has FACE_ATTENDANCE consent but still lacks an ACTIVE primary embedding. */
public record FaceNeedsEnrollStudentResponse(
        UUID rosterStudentId,
        String fullName,
        String className,
        UUID operationVehicleId,
        String vehicleLabel
) {
}
