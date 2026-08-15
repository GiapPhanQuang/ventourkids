package com.ventourkids.management.incidentreview.service;

import com.ventourkids.features.incident.dto.IncidentReportResponse;
import com.ventourkids.features.incident.dto.IncidentSummaryResponse;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.management.incidentreview.dto.EscalateIncidentRequest;
import com.ventourkids.management.incidentreview.dto.IncidentStatisticsResponse;
import com.ventourkids.management.incidentreview.dto.ResolveIncidentRequest;

import java.util.List;
import java.util.UUID;

/**
 * Tour Manager operations on incident reports (UC-INC-03, UC-INC-04, UC-INC-05, UC-INC-06).
 */
public interface IncidentReviewService {

    /**
     * Acknowledge an OPEN incident (UC-INC-03, BR-58).
     */
    IncidentReportResponse acknowledgeIncident(UUID incidentId, UUID managerId);

    /**
     * Escalate incident severity (UC-INC-04, BR-101, BR-102).
     */
    IncidentReportResponse escalateIncident(UUID incidentId, EscalateIncidentRequest req, UUID managerId);

    /**
     * Resolve an incident with resolution note (UC-INC-05, BR-105).
     */
    IncidentReportResponse resolveIncident(UUID incidentId, ResolveIncidentRequest req, UUID managerId);

    /**
     * List all incidents for management view, with optional status filter.
     * School representatives only see incidents for their school.
     */
    List<IncidentSummaryResponse> listIncidents(UUID tourId, IncidentStatus statusFilter, UUID actorId);

    /**
     * Get aggregated statistics (UC-INC-06).
     * School representatives only see statistics for their school.
     */
    IncidentStatisticsResponse getStatistics(UUID tourId, UUID actorId);

    /**
     * Scheduled auto-escalation task — invoked periodically to escalate OPEN
     * incidents that have exceeded the configured acknowledgement timeout (BR-102).
     */
    void autoEscalateStaleIncidents();
}
