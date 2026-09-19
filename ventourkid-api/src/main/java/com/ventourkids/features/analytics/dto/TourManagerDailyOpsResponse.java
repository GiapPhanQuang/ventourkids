package com.ventourkids.features.analytics.dto;

import java.util.List;
import java.util.UUID;

public record TourManagerDailyOpsResponse(
        ActionRequired actionRequired,
        SlaSnapshot slaSnapshot,
        NextSevenDays nextSevenDays,
        QualitySnapshot qualitySnapshot,
        OperatingSummary operatingSummary) {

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

    public record OperatingSummary(
            long operatingToursCount,
            long operatingStudentsCount,
            long totalStudentsInPeriod,
            List<OperatingPlanItem> operatingPlans) {
    }

    public record OperatingPlanItem(
            UUID operationPlanId,
            UUID bookingId,
            String schoolName,
            String tourPackageName,
            String plannedDate,
            String status,
            int studentCount,
            long openIncidentsCount) {
    }
}

