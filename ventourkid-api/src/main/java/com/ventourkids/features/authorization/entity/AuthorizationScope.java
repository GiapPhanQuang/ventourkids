package com.ventourkids.features.authorization.entity;

/**
 * Authorization scopes.
 * <p>
 * Only {@link #FACE_ATTENDANCE} is a parental opt-in consent gate.
 * {@link #GPS_TRACKING} and {@link #MEDIA_VISIBILITY} remain for historical records;
 * they are mandatory tour terms (not opt-in).
 */
public enum AuthorizationScope {
    FACE_ATTENDANCE,
    MEDIA_VISIBILITY,
    GPS_TRACKING
}
