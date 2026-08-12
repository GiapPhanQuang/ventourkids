package com.ventourkids.features.authorization.entity;

/**
 * Authorization scopes.
 * <p>
 * Only {@link #FACE_ATTENDANCE} is a parental opt-in consent gate.
 * {@link #GPS_TRACKING}, {@link #MEDIA_VISIBILITY}, and {@link #LIVESTREAM_ACCESS}
 * remain for historical records; they are mandatory tour terms (not opt-in).
 */
public enum AuthorizationScope {
    FACE_ATTENDANCE,
    MEDIA_VISIBILITY,
    LIVESTREAM_ACCESS,
    GPS_TRACKING
}
