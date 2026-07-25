package com.ventourkids.features.incident.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Published when a missing student is reported (UC-EMG-01, BR-103).
 *
 * <p>This event carries the highest priority (CRITICAL) and must trigger
 * immediate notifications to Tour Manager, Teacher, and Tour Guide.</p>
 *
 * <p>{@code lastTrackerSnapshot} and {@code lastCheckpointId} are auto-attached
 * by the service before publishing (UC-EMG-01 Step 3). Tracker context tells
 * notification consumers whether the snapshot is student-device, vehicle, or
 * no-tracker context.</p>
 */
public record MissingStudentEscalatedEvent(
        UUID incidentId,
        UUID tourId,
        UUID missingStudentId,
        UUID reportedBy,
        UUID lastCheckpointId,
        String lastTrackerSnapshot,
        String trackerType,
        UUID vehicleId,
        UUID studentDeviceId,
        Instant occurredAt) {
}
