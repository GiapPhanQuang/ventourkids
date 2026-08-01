package com.ventourkids.features.notification.entity;

public enum NotificationType {
    BOOKING_UPDATE,
    ATTENDANCE_ALERT,
    INCIDENT_ALERT,
    MISSING_STUDENT,
    TRACKER_ALERT,
    MEDIA_APPROVED,
    PAYMENT_UPDATE,
    /** Operation plan locked to READY — assigned tour guides notified. */
    TOUR_READY,
    SYSTEM
}
