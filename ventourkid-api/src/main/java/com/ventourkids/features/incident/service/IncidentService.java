package com.ventourkids.features.incident.service;

import com.ventourkids.features.incident.dto.AttachEvidenceRequest;
import com.ventourkids.features.incident.dto.CreateIncidentRequest;
import com.ventourkids.features.incident.dto.IncidentEvidenceFileResponse;
import com.ventourkids.features.incident.dto.IncidentEvidenceResponse;
import com.ventourkids.features.incident.dto.IncidentReportResponse;
import com.ventourkids.features.incident.dto.IncidentSummaryResponse;
import com.ventourkids.features.incident.dto.MissingStudentRequest;
import com.ventourkids.features.incident.entity.IncidentStatus;

import java.util.List;
import java.util.UUID;
import java.util.Map;

/**
 * Field-side incident operations (UC-INC-01, UC-INC-02, UC-EMG-01, UC-GUI-03).
 *
 * <p>Covers creation, evidence attachment, and field resolve by Tour Guide / Teacher.
 * Tour Manager acknowledge / escalate / web resolve stay in
 * {@link com.ventourkids.management.incidentreview.service.IncidentReviewService}.</p>
 */
public interface IncidentService {

    /**
     * Create a new incident report (UC-INC-01, UC-GUI-03, BR-101).
     *
     * @param req   the incident details provided by the field actor
     * @param actorId account ID of the authenticated Tour Guide or Teacher
     * @return the persisted incident as a full detail response
     */
    IncidentReportResponse createIncident(CreateIncidentRequest req, UUID actorId);

    /**
     * Attach evidence to an existing open incident (UC-INC-02, BR-59).
     *
     * @param incidentId target incident
     * @param req        evidence payload
     * @param actorId    account ID of the uploader
     * @return the persisted evidence item
     */
    IncidentEvidenceResponse attachEvidence(UUID incidentId, AttachEvidenceRequest req, UUID actorId);

    /**
     * Upload an image file to storage before attaching it as incident evidence (UC-INC-02).
     */
    IncidentEvidenceFileResponse uploadEvidenceFile(UUID tourId, org.springframework.web.multipart.MultipartFile file, UUID actorId);

    /**
     * Handle missing student emergency escalation (UC-EMG-01, BR-103).
     *
     * <p>Automatically:
     * <ul>
     *   <li>Creates a LOST_STUDENT / CRITICAL incident.</li>
     *   <li>Attaches last checkpoint and tracker snapshot context.</li>
     *   <li>Publishes {@link com.ventourkids.features.incident.event.MissingStudentEscalatedEvent}.</li>
     * </ul>
     * </p>
     *
     * @param req     missing student details
     * @param actorId account ID of the reporter
     * @return the created incident
     */
    IncidentReportResponse handleMissingStudent(MissingStudentRequest req, UUID actorId);

    Map<String, Object> previewMissingStudentContext(UUID tourId, UUID rosterStudentId, UUID actorId);

    List<Map<String, Object>> listMissingStudentCandidates(UUID tourId, UUID actorId);

    Map<String, Object> getMissingStudentSnapshot(UUID incidentId, UUID actorId);

    /**
     * Get full detail of a single incident (accessible by reporter and managers).
     */
    IncidentReportResponse getIncidentById(UUID incidentId, UUID actorId);

    /**
     * List incidents for a tour, optionally filtered by status.
     */
    List<IncidentSummaryResponse> getIncidentsByTour(UUID tourId, IncidentStatus statusFilter, UUID actorId);

    /**
     * List incidents reported by a specific field actor (Guide/Teacher self-view).
     */
    List<IncidentSummaryResponse> getIncidentsByReporter(UUID reporterId);

    /**
     * List incidents involving a specific student (UC-PAR-09 — parent view).
     */
    List<IncidentSummaryResponse> getIncidentsByStudent(UUID studentId, UUID requestingParentId);

    /**
     * Field actor (Guide/Teacher assigned or original reporter) marks an incident RESOLVED.
     * Allowed from OPEN / ACKNOWLEDGED / ESCALATED. CLOSED and RESOLVED are rejected.
     */
    IncidentReportResponse resolveFieldIncident(UUID incidentId, String resolutionNote, UUID actorId);

    /**
     * Post-tour archive: every incident for this plan that is not already CLOSED becomes CLOSED.
     * Idempotent. Called from operation-plan COMPLETE paths.
     */
    void archiveIncidentsForCompletedPlan(UUID operationPlanId, UUID bookingId);
}
