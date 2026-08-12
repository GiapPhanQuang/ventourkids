package com.ventourkids.features.incident.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.incident.dto.AttachEvidenceRequest;
import com.ventourkids.features.incident.dto.CreateIncidentRequest;
import com.ventourkids.features.incident.dto.IncidentEvidenceResponse;
import com.ventourkids.features.incident.dto.IncidentReportResponse;
import com.ventourkids.features.incident.dto.IncidentSummaryResponse;
import com.ventourkids.features.incident.dto.MissingStudentRequest;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.service.IncidentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import com.ventourkids.management.incidentreview.dto.ResolveIncidentRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;
import com.ventourkids.features.incident.dto.IncidentEvidenceFileResponse;

import java.util.List;
import java.util.UUID;

/**
 * Field-side incident endpoints (UC-INC-01, UC-INC-02, UC-EMG-01, UC-GUI-03).
 *
 * <p>Used by the Mobile app (Tour Guide, Teacher). No DELETE endpoint exists
 * by design — incident records are never deleted (BR-58).</p>
 *
 * <p>Authorization is permission-based ({@code hasAuthority}) per ADR-05.
 * {@code TRACKING_INCIDENT_MANAGE} is accepted as a transitional alias for field
 * actors whose JWT was issued before {@code INCIDENT_*} codes were seeded.</p>
 */
@RestController
@RequestMapping("/api/v1/incidents")
public class IncidentController {

    // Object-level checks in IncidentAccessPolicyService authorize imported field adults.
    private static final String FIELD_REPORT = "isAuthenticated()";
    private static final String FIELD_VIEW = "isAuthenticated()";

    private final IncidentService incidentService;

    public IncidentController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    /**
     * Create a new incident report (UC-INC-01, UC-GUI-03).
     */
    @PostMapping
    @PreAuthorize(FIELD_REPORT)
    public ResponseEntity<ApiResponse<IncidentReportResponse>> create(
            @Valid @RequestBody CreateIncidentRequest req,
            Authentication authentication) {
        IncidentReportResponse response = incidentService.createIncident(req, actorId(authentication));
        return ResponseEntity.status(201).body(ApiResponse.success("Incident report created successfully", response));
    }

    /**
     * Attach evidence to an existing incident (UC-INC-02).
     */
    @PostMapping("/{id}/evidence")
    @PreAuthorize(FIELD_REPORT)
    public ResponseEntity<ApiResponse<IncidentEvidenceResponse>> attachEvidence(
            @PathVariable UUID id,
            @Valid @RequestBody AttachEvidenceRequest req,
            Authentication authentication) {
        IncidentEvidenceResponse response = incidentService.attachEvidence(id, req, actorId(authentication));
        return ResponseEntity.status(201).body(ApiResponse.success("Evidence attached successfully", response));
    }

    /**
     * Upload an image file before attaching it as incident evidence (UC-INC-02).
     */
    @PostMapping(value = "/evidence-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(FIELD_REPORT)
    public ResponseEntity<ApiResponse<IncidentEvidenceFileResponse>> uploadEvidenceFile(
            @RequestParam UUID tourId,
            @RequestPart("file") MultipartFile file,
            Authentication authentication) {
        IncidentEvidenceFileResponse response =
                incidentService.uploadEvidenceFile(tourId, file, actorId(authentication));
        return ResponseEntity.status(201).body(ApiResponse.success("Evidence file uploaded", response));
    }

    /**
     * Report a missing student — emergency escalation (UC-EMG-01, BR-103).
     */
    @PostMapping("/missing-student")
    @PreAuthorize(FIELD_REPORT)
    public ResponseEntity<ApiResponse<IncidentReportResponse>> missingStudent(
            @Valid @RequestBody MissingStudentRequest req,
            Authentication authentication) {
        IncidentReportResponse response = incidentService.handleMissingStudent(req, actorId(authentication));
        return ResponseEntity.status(201).body(ApiResponse.success("Missing student alert created", response));
    }

    @GetMapping("/missing-student-context")
    @PreAuthorize(FIELD_REPORT)
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> missingStudentContext(
            @RequestParam UUID tourId, @RequestParam UUID rosterStudentId, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Missing student context retrieved",
                incidentService.previewMissingStudentContext(tourId, rosterStudentId, actorId(authentication))));
    }

    @GetMapping("/missing-student-candidates")
    @PreAuthorize(FIELD_REPORT)
    public ResponseEntity<ApiResponse<List<java.util.Map<String, Object>>>> missingStudentCandidates(
            @RequestParam UUID tourId, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Missing student candidates retrieved",
                incidentService.listMissingStudentCandidates(tourId, actorId(authentication))));
    }

    @GetMapping("/{id}/missing-student-snapshot")
    @PreAuthorize(FIELD_VIEW)
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> missingStudentSnapshot(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Missing student snapshot retrieved",
                incidentService.getMissingStudentSnapshot(id, actorId(authentication))));
    }

    /**
     * Field resolve — Guide/Teacher assigned to the tour (or original reporter).
     * Allowed from OPEN / ACKNOWLEDGED / ESCALATED. CLOSED is locked.
     */
    @PatchMapping("/{id}/resolve")
    @PreAuthorize(FIELD_REPORT)
    public ResponseEntity<ApiResponse<IncidentReportResponse>> resolve(
            @PathVariable UUID id,
            @Valid @RequestBody ResolveIncidentRequest req,
            Authentication authentication) {
        IncidentReportResponse response = incidentService.resolveFieldIncident(
                id, req.getResolutionNote(), actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Incident resolved successfully", response));
    }

    /**
     * Get full detail of an incident (UC-INC-01 reporter view, UC-INC-03 manager view).
     */
    @GetMapping("/{id}")
    @PreAuthorize(FIELD_VIEW)
    public ResponseEntity<ApiResponse<IncidentReportResponse>> findById(
            @PathVariable UUID id,
            Authentication authentication) {
        IncidentReportResponse response = incidentService.getIncidentById(id, actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Incident retrieved successfully", response));
    }

    /**
     * List incidents for a tour, optionally filtered by status.
     * Accessible by Guide, Teacher, and Manager.
     */
    @GetMapping
    @PreAuthorize(FIELD_VIEW)
    public ResponseEntity<ApiResponse<List<IncidentSummaryResponse>>> listByTour(
            @RequestParam UUID tourId,
            @RequestParam(required = false) IncidentStatus status,
            Authentication authentication) {
        List<IncidentSummaryResponse> response =
                incidentService.getIncidentsByTour(tourId, status, actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Incidents retrieved successfully", response));
    }

    /**
     * List incidents reported by the authenticated field actor (self-view).
     */
    @GetMapping("/my")
    @PreAuthorize(FIELD_REPORT)
    public ResponseEntity<ApiResponse<List<IncidentSummaryResponse>>> listMine(Authentication authentication) {
        List<IncidentSummaryResponse> response = incidentService.getIncidentsByReporter(actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success("My incidents retrieved successfully", response));
    }

    /**
     * List incidents involving a specific student — parent readonly view (UC-PAR-09).
     */
    @GetMapping("/by-student/{studentId}")
    @PreAuthorize("hasAnyAuthority('INCIDENT_VIEW_CHILD', 'INCIDENT_MANAGE')")
    public ResponseEntity<ApiResponse<List<IncidentSummaryResponse>>> listByStudent(
            @PathVariable UUID studentId,
            Authentication authentication) {
        List<IncidentSummaryResponse> response = incidentService.getIncidentsByStudent(
                studentId, actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Student incidents retrieved successfully", response));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
