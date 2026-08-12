package com.ventourkids.features.notification.entity;

public enum NotificationType {
    BOOKING_UPDATE,
    ATTENDANCE_ALERT,
    INCIDENT_ALERT,
    MISSING_STUDENT,
    TRACKER_ALERT,
    LIVESTREAM_STARTED,
    MEDIA_APPROVED,
    MEDIA_REJECTED,
    PAYMENT_UPDATE,
    /** Operation plan locked to READY - assigned tour guides notified. */
    TOUR_READY,
    TOUR_STATUS_UPDATE,
    SYSTEM
}
