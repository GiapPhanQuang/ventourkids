package com.ventourkids.management.incidentreview.dto;

import java.util.Map;

/**
 * Aggregated incident statistics response (UC-INC-06).
 *
 * <p>Provides counts for the statistics dashboard — by status, severity, type,
 * and average resolution time in minutes.</p>
 */
public record IncidentStatisticsResponse(
        long totalIncidents,
        Map<String, Long> countByStatus,
        Map<String, Long> countBySeverity,
        Map<String, Long> countByType,
        Double avgResolutionMinutes) {
}
