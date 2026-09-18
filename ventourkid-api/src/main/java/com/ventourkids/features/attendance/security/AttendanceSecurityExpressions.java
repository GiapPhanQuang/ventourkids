package com.ventourkids.features.attendance.security;

/**
 * Shared Spring Security expressions for field attendance APIs.
 */
public final class AttendanceSecurityExpressions {

    public static final String CAN_OPERATE_ATTENDANCE =
            "hasAuthority('ATTENDANCE_OPERATE') or hasAnyRole('TOUR_GUIDE','TEACHER','TOUR_OPERATOR_STAFF','TOUR_MANAGER','ADMIN','SCHOOL_REPRESENTATIVE')";

    private AttendanceSecurityExpressions() {
    }
}
