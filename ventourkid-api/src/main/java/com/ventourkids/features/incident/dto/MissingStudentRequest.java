package com.ventourkids.features.incident.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Request body for the missing student emergency escalation (UC-EMG-01, BR-103).
 *
 * <p>The service automatically attaches:
 * <ul>
 *   <li>Last confirmed checkpoint for the tour/group.</li>
 *   <li>Latest available tracker telemetry snapshot for the student.</li>
 *   <li>Last attendance/headcount status.</li>
 * </ul>
 * These fields are not sent by the client — they are resolved server-side.</p>
 */
public class MissingStudentRequest {

    @NotNull
    private UUID tourId;

    @NotNull
    private UUID missingStudentId;

    /** Optional free-text describing circumstances when the student was last seen. */
    private String lastSeenDescription;

    /** GPS latitude from the reporter's device at time of report. */
    private Double reporterLatitude;

    /** GPS longitude from the reporter's device at time of report. */
    private Double reporterLongitude;

    /** Last confirmed checkpoint, if known by the field client. */
    private UUID lastCheckpointId;

    /**
     * Tracker source hint: STUDENT_GPS, VEHICLE_GPS, or NONE.
     * Defaults to NONE in the service when omitted.
     */
    private String trackerType;

    /** Vehicle tracker context when trackerType is VEHICLE_GPS. */
    private UUID vehicleId;

    /** Student device context when trackerType is STUDENT_GPS. */
    private UUID studentDeviceId;

    /** True when submitted from offline mode and being synced later (FR-21). */
    private boolean offlineCreated = false;

    // ─── Getters & Setters ────────────────────────────────────────────────────

    public UUID getTourId() { return tourId; }
    public void setTourId(UUID tourId) { this.tourId = tourId; }

    public UUID getMissingStudentId() { return missingStudentId; }
    public void setMissingStudentId(UUID missingStudentId) { this.missingStudentId = missingStudentId; }

    public String getLastSeenDescription() { return lastSeenDescription; }
    public void setLastSeenDescription(String lastSeenDescription) {
        this.lastSeenDescription = lastSeenDescription;
    }

    public Double getReporterLatitude() { return reporterLatitude; }
    public void setReporterLatitude(Double reporterLatitude) { this.reporterLatitude = reporterLatitude; }

    public Double getReporterLongitude() { return reporterLongitude; }
    public void setReporterLongitude(Double reporterLongitude) { this.reporterLongitude = reporterLongitude; }

    public UUID getLastCheckpointId() { return lastCheckpointId; }
    public void setLastCheckpointId(UUID lastCheckpointId) { this.lastCheckpointId = lastCheckpointId; }

    public String getTrackerType() { return trackerType; }
    public void setTrackerType(String trackerType) { this.trackerType = trackerType; }

    public UUID getVehicleId() { return vehicleId; }
    public void setVehicleId(UUID vehicleId) { this.vehicleId = vehicleId; }

    public UUID getStudentDeviceId() { return studentDeviceId; }
    public void setStudentDeviceId(UUID studentDeviceId) { this.studentDeviceId = studentDeviceId; }

    public boolean isOfflineCreated() { return offlineCreated; }
    public void setOfflineCreated(boolean offlineCreated) { this.offlineCreated = offlineCreated; }
}
