package com.ventourkids.features.analytics.dto;

import java.util.List;

public record TourManagerDailyOpsResponse(
        ActionRequired actionRequired,
        SlaSnapshot slaSnapshot,
        NextSevenDays nextSevenDays,
        QualitySnapshot qualitySnapshot) {

    public record ActionRequired(
            long plansPendingApproval,
            long openIncidents) {
    }

    public record SlaSnapshot(
            long overdueApprovalPlans,
            long overduePostTourReports) {
    }

    public record NextSevenDays(
            List<DayLoad> loads,
            String hotspotDate,
            long hotspotCount) {
    }

    public record DayLoad(
            String date,
            long planCount) {
    }

    public record QualitySnapshot(
            long lowRatingCount,
            double incidentRatePct,
            long plansWithIncident,
            long totalPlans) {
    }
}
