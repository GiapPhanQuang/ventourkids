package com.ventourkids.features.notification.entity;

public enum NotificationType {
    BOOKING_UPDATE,
    ATTENDANCE_ALERT,
    INCIDENT_ALERT,
    MISSING_STUDENT,
    TRACKER_ALERT,
    MEDIA_APPROVED,
    MEDIA_REJECTED,
    PAYMENT_UPDATE,
    /** Operation plan locked to READY - assigned tour guides notified. */
    TOUR_READY,
    TOUR_STATUS_UPDATE,
    /** Teacher signed vehicle inspection as unsafe — lead operator must replace vehicle. */
    VEHICLE_INSPECTION_FAILED,
    /** Ops replaced plate/driver after an inspection fail — notify school + vehicle teachers. */
    VEHICLE_REPLACED_AFTER_INSPECTION,
    SYSTEM
}
