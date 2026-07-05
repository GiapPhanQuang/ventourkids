package com.ventourkids.management.admin.dto;

import java.time.Instant;
import java.util.List;

public record AdminDashboardResponse(
        long totalAccounts,
        long activeAccounts,
        long lockedAccounts,
        long totalSchools,
        long activeSchools,
        long activeSessions,
        long pendingErasureRequests,
        List<RoleSummaryResponse> roles,
        List<AuditLogResponse> recentAuditEvents,
        List<SystemHealthResponse> systemHealth
) {
    public record SystemHealthResponse(String name, String status, String detail, Instant checkedAt) {
    }
}
