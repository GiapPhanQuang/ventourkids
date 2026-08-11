package com.ventourkids.features.authorization.dto;

/** One face-enrollment reminder, relative to the planned tour date in Vietnam time. */
public record FaceEnrollmentReminderSchedule(Integer daysBefore, String time) {}
