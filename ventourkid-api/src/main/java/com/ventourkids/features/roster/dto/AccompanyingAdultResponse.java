package com.ventourkids.features.roster.dto;

import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingProvisionStatus;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Accompanying adult row for roster list UI.
 */
public record AccompanyingAdultResponse(
        UUID id,
        UUID bookingId,
        UUID importBatchId,
        Integer rowNumber,
        AccompanyingParticipantRole participantRole,
        String fullName,
        String fullNameMasked,
        String phone,
        String phoneMasked,
        String email,
        String assignedClassName,
        UUID operationVehicleId,
        AccompanyingRosterStatus rosterStatus,
        AccompanyingProvisionStatus accountProvisionStatus,
        UUID userProfileId,
        Instant createdAt,
        Instant updatedAt) {
}
