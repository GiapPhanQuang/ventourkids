package com.ventourkids.features.facevector.dto;

import java.util.UUID;

/**
 * Student on the teacher's assigned vehicle(s) with FACE_ATTENDANCE consent, plus whether they
 * already have an ACTIVE primary face embedding. Unlike {@link FaceNeedsEnrollStudentResponse}
 * (which only lists students still missing enrollment), this lists EVERY eligible student so the
 * mobile UI can show the full managed roster with an "already enrolled — tap to re-capture" note
 * instead of hiding already-enrolled students entirely.
 */
public record FaceEnrollStatusStudentResponse(
        UUID rosterStudentId,
        String fullName,
        String className,
        UUID operationVehicleId,
        String vehicleLabel,
        boolean alreadyEnrolled
) {
}
