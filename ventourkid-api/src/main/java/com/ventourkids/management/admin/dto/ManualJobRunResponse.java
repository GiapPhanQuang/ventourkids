package com.ventourkids.management.admin.dto;

public record ManualJobRunResponse(
        String jobKey,
        int duePlanCount,
        int processedCount,
        long elapsedMs,
        String message
) {
}
