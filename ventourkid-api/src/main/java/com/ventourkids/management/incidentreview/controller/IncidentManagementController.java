package com.ventourkids.management.incidentreview.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.incident.dto.IncidentReportResponse;
import com.ventourkids.features.incident.dto.IncidentSummaryResponse;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.management.incidentreview.dto.EscalateIncidentRequest;
import com.ventourkids.management.incidentreview.dto.IncidentStatisticsResponse;
import com.ventourkids.management.incidentreview.dto.ResolveIncidentRequest;
import com.ventourkids.management.incidentreview.service.IncidentReviewService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Tour Manager incident management endpoints (UC-INC-03, UC-INC-04, UC-INC-05, UC-INC-06).
 *
 * <p>Accessible only from the web admin dashboard.
 * Permission-based authorization per ADR-05 ({@code INCIDENT_MANAGE}).</p>
 */
@RestController
@RequestMapping("/api/v1/management/incidents")
public class IncidentManagementController {

    private final IncidentReviewService reviewService;

    public IncidentManagementController(IncidentReviewService reviewService) {
        this.reviewService = reviewService;
    }

    /**
     * List incidents with optional tour and status filter.
     */
    @GetMapping
    @PreAuthorize("hasAnyAuthority('INCIDENT_VIEW', 'INCIDENT_MANAGE')")
    public ResponseEntity<ApiResponse<List<IncidentSummaryResponse>>> list(
            @RequestParam(required = false) UUID tourId,
            @RequestParam(required = false) IncidentStatus status,
            Authentication authentication) {
        List<IncidentSummaryResponse> response =
                reviewService.listIncidents(tourId, status, actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Incidents retrieved successfully", response));
    }

    /**
     * Acknowledge an incident — UC-INC-03.
     */
    @PatchMapping("/{id}/acknowledge")
    @PreAuthorize("hasAuthority('INCIDENT_MANAGE')")
    public ResponseEntity<ApiResponse<IncidentReportResponse>> acknowledge(
            @PathVariable UUID id,
            Authentication authentication) {
        IncidentReportResponse response = reviewService.acknowledgeIncident(id, actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Incident acknowledged", response));
    }

    /**
     * Escalate an incident severity — UC-INC-04.
     */
    @PatchMapping("/{id}/escalate")
    @PreAuthorize("hasAuthority('INCIDENT_MANAGE')")
    public ResponseEntity<ApiResponse<IncidentReportResponse>> escalate(
            @PathVariable UUID id,
            @Valid @RequestBody EscalateIncidentRequest req,
            Authentication authentication) {
        IncidentReportResponse response = reviewService.escalateIncident(id, req, actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Incident escalated", response));
    }

    /**
     * Resolve an incident with resolution note — UC-INC-05.
     */
    @PatchMapping("/{id}/resolve")
    @PreAuthorize("hasAuthority('INCIDENT_MANAGE')")
    public ResponseEntity<ApiResponse<IncidentReportResponse>> resolve(
            @PathVariable UUID id,
            @Valid @RequestBody ResolveIncidentRequest req,
            Authentication authentication) {
        IncidentReportResponse response = reviewService.resolveIncident(id, req, actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Incident resolved", response));
    }

    /**
     * Aggregated statistics — UC-INC-06.
     */
    @GetMapping("/statistics")
    @PreAuthorize("hasAnyAuthority('INCIDENT_VIEW', 'INCIDENT_MANAGE')")
    public ResponseEntity<ApiResponse<IncidentStatisticsResponse>> statistics(
            @RequestParam(required = false) UUID tourId,
            Authentication authentication) {
        IncidentStatisticsResponse response = reviewService.getStatistics(tourId, actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Statistics retrieved successfully", response));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
