package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TrackerLocationDto;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class TrackingVisibilityService {
    public TrackerLocationDto sanitize(TelemetryEvent event, String role, boolean rawAccessAllowed) {
        boolean canSeeDevice = rawAccessAllowed || isInternalRole(role);
        return new TrackerLocationDto(
                event.getAssignmentId(),
                canSeeDevice ? event.getDevice().getId() : null,
                event.getLatitude(),
                event.getLongitude(),
                event.getAccuracyMeters(),
                event.getDevice().getTrackerState(),
                event.getBatteryLevel(),
                event.getSourceType().name(),
                event.getRecordedAt(),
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
        if ("SALES_STAFF".equalsIgnoreCase(role)) {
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

    private boolean isInternalRole(String role) {
        return "ADMIN".equalsIgnoreCase(role)
                || "TOUR_MANAGER".equalsIgnoreCase(role)
                || "TOUR_GUIDE".equalsIgnoreCase(role);
    }

    private void deny() {
        throw new AppException(
                TrackingErrorCodes.LOCATION_SCOPE_DENIED,
                "Tracking location scope denied",
                HttpStatus.FORBIDDEN);
    }
}
