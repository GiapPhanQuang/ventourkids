package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TrackerLocationDto;
import com.ventourkids.features.tracking.entity.LatestTrackerLocation;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class TrackingVisibilityService {
    public TrackerLocationDto sanitize(TelemetryEvent event, String role, boolean rawAccessAllowed) {
        return sanitize(event, null, role, rawAccessAllowed);
    }

    public TrackerLocationDto sanitize(TelemetryEvent event, TrackerAssignment assignment, String role, boolean rawAccessAllowed) {
        boolean canSeeDevice = rawAccessAllowed || isOperationalRole(role);
        boolean canSeeTarget = canSeeDevice;
        long age = Math.max(0, java.time.Instant.now().getEpochSecond() - event.getRecordedAt().getEpochSecond());
        com.ventourkids.features.tracking.entity.AssignmentTargetType targetType = assignment != null ? assignment.getTargetType() : com.ventourkids.features.tracking.entity.AssignmentTargetType.VEHICLE;
        java.util.UUID targetId = assignment != null ? assignment.getTargetId() : null;
        return new TrackerLocationDto(
                event.getAssignmentId(),
                targetType,
                canSeeTarget ? targetId : null,
                canSeeDevice ? event.getDevice().getId() : null,
                event.getFilteredLatitude() != null ? event.getFilteredLatitude() : event.getLatitude(),
                event.getFilteredLongitude() != null ? event.getFilteredLongitude() : event.getLongitude(),
                event.getAccuracyMeters(),
                event.getDerivedSpeedKph() != null ? event.getDerivedSpeedKph() : event.getSpeedKph(),
                event.getQualityStatus() != null ? event.getQualityStatus().name() : null,
                event.getDevice().getTrackerState(),
                event.getBatteryLevel(),
                event.getSignalQuality(),
                event.getSourceType().name(),
                event.getRecordedAt(),
                event.getReceivedAt(),
                age,
                canSeeDevice);
    }

    public TrackerLocationDto sanitize(
            LatestTrackerLocation latest,
            TrackerAssignment assignment,
            String role,
            boolean rawAccessAllowed) {
        boolean canSeeDevice = rawAccessAllowed || isOperationalRole(role);
        boolean canSeeTarget = canSeeDevice;
        long age = Math.max(0, java.time.Instant.now().getEpochSecond() - latest.getRecordedAt().getEpochSecond());
        return new TrackerLocationDto(
                latest.getAssignmentId(),
                assignment.getTargetType(),
                canSeeTarget ? assignment.getTargetId() : null,
                canSeeDevice ? latest.getDeviceId() : null,
                latest.getLatitude(),
                latest.getLongitude(),
                latest.getAccuracyMeters(),
                latest.getSpeedKph(),
                latest.getQualityStatus(),
                assignment.getDevice().getTrackerState(),
                latest.getBatteryLevel(),
                latest.getSignalQuality(),
                "GPS",
                latest.getRecordedAt(),
                latest.getReceivedAt(),
                age,
                canSeeDevice);
    }

    public void assertParentVehicleScope(boolean linkedChildTour) {
        if (!linkedChildTour) {
            deny();
        }
    }

    public void assertParentSelectedStudentScope(boolean ownChild, boolean selectedTracker, boolean validReason,
            boolean schoolConfirmedAuthorization) {
        if (!ownChild || !selectedTracker || !validReason || !schoolConfirmedAuthorization) {
            deny();
        }
    }

    public void assertSalesStaffCannotViewSelectedChildGps(String role) {
        if ("SALES_STAFF".equalsIgnoreCase(role) || "ROLE_SALES_STAFF".equalsIgnoreCase(role)) {
            deny();
        }
    }

    public void assertPreciseTelemetryAllowed(boolean allowed, boolean reasonPresent) {
        if (!reasonPresent) {
            throw new AppException(
                    TrackingErrorCodes.AUDIT_REASON_REQUIRED,
                    "Audit reason is required",
                    HttpStatus.BAD_REQUEST);
        }
        if (!allowed) {
            deny();
        }
    }

    private boolean isOperationalRole(String role) {
        if (role == null) {
            return false;
        }
        String cleanRole = role.startsWith("ROLE_") ? role.substring(5) : role;
        return "TOUR_MANAGER".equalsIgnoreCase(cleanRole)
                || "TOUR_GUIDE".equalsIgnoreCase(cleanRole)
                || "TOUR_OPERATOR_STAFF".equalsIgnoreCase(cleanRole);
    }

    private void deny() {
        throw new AppException(
                TrackingErrorCodes.LOCATION_SCOPE_DENIED,
                "Tracking location scope denied",
                HttpStatus.FORBIDDEN);
    }
}
