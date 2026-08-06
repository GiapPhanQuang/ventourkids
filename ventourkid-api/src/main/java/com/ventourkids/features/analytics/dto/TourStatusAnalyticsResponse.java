package com.ventourkids.features.analytics.dto;

import java.util.List;

public record TourStatusAnalyticsResponse(
        List<StatusCount> bookingStatuses,
        List<StatusCount> operationPlanStatuses) {

    public record StatusCount(String status, long count) {
    }
}
