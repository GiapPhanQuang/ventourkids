package com.ventourkids.management.gpsdevice.dto;

import com.ventourkids.management.gpsdevice.entity.TrackerStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class ChangeTrackerStatusRequest {
    @NotNull
    private TrackerStatus status;

    /** Service enforce bắt buộc khi to ∈ {LOST, RETIRED} — TRK_REASON_REQUIRED. */
    @Size(max = 500)
    private String reason;

    public TrackerStatus getStatus() {
        return status;
    }

    public void setStatus(TrackerStatus status) {
        this.status = status;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
