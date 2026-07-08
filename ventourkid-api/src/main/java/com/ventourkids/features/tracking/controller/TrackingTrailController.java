package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.IncidentTraceDto;
import com.ventourkids.features.tracking.dto.LastKnownLocationDto;
import com.ventourkids.features.tracking.dto.TrailPointDto;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import com.ventourkids.features.tracking.service.IncidentTraceService;
import com.ventourkids.features.tracking.service.LastKnownLocationService;
import com.ventourkids.features.tracking.service.TrackingAuditPersistenceService;
import com.ventourkids.features.tracking.service.TrackingErrorCodes;
import com.ventourkids.features.tracking.service.TrackingScopeService;
import com.ventourkids.features.tracking.service.TrackingTrailService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tracking")
public class TrackingTrailController {
    private final TrackingTrailService trackingTrailService;
    private final LastKnownLocationService lastKnownLocationService;
    private final IncidentTraceService incidentTraceService;
    private final TrackingScopeService trackingScopeService;
    private final TrackingAuditPersistenceService auditPersistenceService;

    public TrackingTrailController(TrackingTrailService trackingTrailService,
                                   LastKnownLocationService lastKnownLocationService,
                                   IncidentTraceService incidentTraceService,
                                   TrackingScopeService trackingScopeService,
                                   TrackingAuditPersistenceService auditPersistenceService) {
        this.trackingTrailService = trackingTrailService;
        this.lastKnownLocationService = lastKnownLocationService;
        this.incidentTraceService = incidentTraceService;
        this.trackingScopeService = trackingScopeService;
        this.auditPersistenceService = auditPersistenceService;
    }

    @GetMapping("/assignments/{assignmentId}/trail")
    public ApiResponse<List<TrailPointDto>> assignmentTrail(
            @PathVariable UUID assignmentId,
            @RequestParam(required = false) UUID operationPlanId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestHeader(value = "X-Audit-Reason", required = false) String auditReason,
            @RequestHeader(value = "X-Tracking-Audit-Reason", required = false) String trackingAuditReason,
            Authentication authentication) {
        String reason = reason(auditReason, trackingAuditReason);
        if (!trackingScopeService.canViewAssignmentTrail(authentication, operationPlanId, assignmentId, hasReason(reason))) {
            if (!hasReason(reason)) {
                throw new AppException(TrackingErrorCodes.AUDIT_REASON_REQUIRED, "Audit reason is required", HttpStatus.BAD_REQUEST);
            }
            throw new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, "Scope denied", HttpStatus.FORBIDDEN);
        }
        return ApiResponse.success("Assignment trail", trackingTrailService.getTrail(assignmentId, from, to));
    }

    @GetMapping("/students/{studentId}/last-known-location")
    public ApiResponse<LastKnownLocationDto> studentLastKnownLocation(
            @PathVariable UUID studentId,
            @RequestParam(required = false) UUID operationPlanId,
            @RequestHeader(value = "X-Audit-Reason", required = false) String auditReason,
            @RequestHeader(value = "X-Tracking-Audit-Reason", required = false) String trackingAuditReason,
            Authentication authentication,
            HttpServletRequest request) {
        String reason = reason(auditReason, trackingAuditReason);
        if (!hasReason(reason)) {
            auditSelected(authentication, operationPlanId, studentId, null,
                    TrackingAuditAction.VIEW_SELECTED_STUDENT_LAST_KNOWN, reason, "DENIED", request);
            throw new AppException(TrackingErrorCodes.AUDIT_REASON_REQUIRED, "Audit reason is required", HttpStatus.BAD_REQUEST);
        }
        if (!trackingScopeService.canViewSelectedStudentLatest(authentication, operationPlanId, studentId)) {
            auditSelected(authentication, operationPlanId, studentId, null,
                    TrackingAuditAction.VIEW_SELECTED_STUDENT_LAST_KNOWN, reason, "DENIED", request);
            throw new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, "Scope denied", HttpStatus.FORBIDDEN);
        }
        LastKnownLocationDto lastKnown = lastKnownLocationService.getLastKnownLocation(studentId, operationPlanId).orElse(null);
        auditSelected(authentication, operationPlanId, studentId, lastKnown != null ? lastKnown.assignmentId() : null,
                TrackingAuditAction.VIEW_SELECTED_STUDENT_LAST_KNOWN, reason, "ALLOWED", request);
        return ApiResponse.success("Student last known location", lastKnown);
    }

    @GetMapping("/students/{studentId}/trail")
    public ApiResponse<List<TrailPointDto>> studentTrail(
            @PathVariable UUID studentId,
            @RequestParam(required = false) UUID operationPlanId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestHeader(value = "X-Audit-Reason", required = false) String auditReason,
            @RequestHeader(value = "X-Tracking-Audit-Reason", required = false) String trackingAuditReason,
            Authentication authentication,
            HttpServletRequest request) {
        String reason = reason(auditReason, trackingAuditReason);
        if (!trackingScopeService.canViewSelectedStudentTrail(authentication, operationPlanId, studentId, hasReason(reason))) {
            auditSelected(authentication, operationPlanId, studentId, null,
                    TrackingAuditAction.VIEW_SELECTED_STUDENT_TRAIL, reason, "DENIED", request);
            if (!hasReason(reason)) {
                throw new AppException(TrackingErrorCodes.AUDIT_REASON_REQUIRED, "Audit reason is required", HttpStatus.BAD_REQUEST);
            }
            throw new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, "Scope denied", HttpStatus.FORBIDDEN);
        }

        LastKnownLocationDto lastKnown = lastKnownLocationService.getLastKnownLocation(studentId, operationPlanId)
                .orElseThrow(() -> new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, "Not found", HttpStatus.NOT_FOUND));

        List<TrailPointDto> trail = trackingTrailService.getTrail(lastKnown.assignmentId(), from, to);

        auditSelected(authentication, operationPlanId, studentId, lastKnown.assignmentId(),
                TrackingAuditAction.VIEW_SELECTED_STUDENT_TRAIL, reason, "ALLOWED", request);

        return ApiResponse.success("Student trail", trail);
    }

    @GetMapping("/students/{studentId}/incident-trace")
    public ApiResponse<IncidentTraceDto> studentIncidentTrace(
            @PathVariable UUID studentId,
            @RequestParam(required = false) UUID operationPlanId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestHeader(value = "X-Audit-Reason", required = false) String auditReason,
            @RequestHeader(value = "X-Tracking-Audit-Reason", required = false) String trackingAuditReason,
            Authentication authentication,
            HttpServletRequest request) {
        String reason = reason(auditReason, trackingAuditReason);
        if (!trackingScopeService.canViewSelectedStudentTrail(authentication, operationPlanId, studentId, hasReason(reason))) {
            auditSelected(authentication, operationPlanId, studentId, null,
                    TrackingAuditAction.VIEW_INCIDENT_TRACE, reason, "DENIED", request);
            if (!hasReason(reason)) {
                throw new AppException(TrackingErrorCodes.AUDIT_REASON_REQUIRED, "Audit reason is required", HttpStatus.BAD_REQUEST);
            }
            throw new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, "Scope denied", HttpStatus.FORBIDDEN);
        }
        IncidentTraceDto trace = incidentTraceService.getIncidentTrace(studentId, operationPlanId, from, to);
        UUID assignmentId = trace.selectedStudentLocation() != null ? trace.selectedStudentLocation().assignmentId() : null;
        auditSelected(authentication, operationPlanId, studentId, assignmentId,
                TrackingAuditAction.VIEW_INCIDENT_TRACE, reason, "ALLOWED", request);
        return ApiResponse.success("Incident trace", trace);
    }

    private String reason(String auditReason, String trackingAuditReason) {
        return auditReason != null && !auditReason.isBlank() ? auditReason : trackingAuditReason;
    }

    private boolean hasReason(String reason) {
        return reason != null && !reason.isBlank();
    }

    private void auditSelected(Authentication authentication, UUID operationPlanId, UUID studentId, UUID assignmentId,
                               TrackingAuditAction action, String reason, String result, HttpServletRequest request) {
        auditPersistenceService.record(extractActorId(authentication), extractRole(authentication), operationPlanId,
                AssignmentTargetType.SELECTED_STUDENT, studentId, assignmentId, action, reason, result,
                request != null ? request.getRequestURI() : null);
    }

    private UUID extractActorId(Authentication auth) {
        if (auth == null || auth.getName() == null) return null;
        try {
            return UUID.fromString(auth.getName());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private String extractRole(Authentication auth) {
        if (auth == null || auth.getAuthorities() == null) return null;
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(r -> r.startsWith("ROLE_") ? r.substring(5) : r)
                .findFirst()
                .orElse(null);
    }
}
