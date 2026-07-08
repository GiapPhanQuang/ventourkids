package com.ventourkids.features.tracking.service;

public final class TrackingErrorCodes {
    public static final String TELEMETRY_VALIDATION_FAILED = "TRK_TELEMETRY_VALIDATION_FAILED";
    public static final String INVALID_DEVICE_CREDENTIAL = "TRK_INVALID_DEVICE_CREDENTIAL";
    public static final String TELEMETRY_DUPLICATE = "TRK_TELEMETRY_DUPLICATE";
    public static final String TELEMETRY_OUT_OF_ORDER = "TRK_TELEMETRY_OUT_OF_ORDER";
    public static final String REPLAY_DETECTED = "TRK_REPLAY_DETECTED";
    public static final String LOCATION_SCOPE_DENIED = "TRK_LOCATION_SCOPE_DENIED";
    public static final String SELECTED_TRACKER_REASON_REQUIRED = "TRK_SELECTED_TRACKER_REASON_REQUIRED";
    public static final String SELECTED_TRACKER_AUTHORIZATION_REQUIRED = "TRK_SELECTED_TRACKER_AUTHORIZATION_REQUIRED";
    public static final String DEVICE_ALREADY_ASSIGNED = "TRK_DEVICE_ALREADY_ASSIGNED";
    public static final String QR_DEVICE_CODE_INVALID = "TRK_QR_DEVICE_CODE_INVALID";
    public static final String AUDIT_REASON_REQUIRED = "TRK_AUDIT_REASON_REQUIRED";
    public static final String DEVICE_ALREADY_REGISTERED = "TRK_DEVICE_ALREADY_REGISTERED";
    public static final String DEVICE_NOT_FOUND = "TRK_DEVICE_NOT_FOUND";
    public static final String TRAIL_WINDOW_TOO_LARGE = "TRK_TRAIL_WINDOW_TOO_LARGE";

    private TrackingErrorCodes() {
    }
}
