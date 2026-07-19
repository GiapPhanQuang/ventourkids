package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TrackingAlertDto;
import com.ventourkids.features.tracking.dto.TrackingSosRequest;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.entity.TrackingAlertSeverity;
import com.ventourkids.features.tracking.entity.TrackingAlertStatus;
import com.ventourkids.features.tracking.entity.TrackingAlertType;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class TrackingAlertOperationService {
    private final TrackingAlertRepository alertRepository;
    private final TrackerAssignmentRepository assignmentRepository;
    private final TrackingAlertService alertService;
    private final TrackingOperationAccessRepository accessRepository;
    private final TrackingScopeService scopeService;
    private final TrackingAuditPersistenceService auditService;
    private final ObjectMapper objectMapper;

    public TrackingAlertOperationService(
            TrackingAlertRepository alertRepository,
            TrackerAssignmentRepository assignmentRepository,
            TrackingAlertService alertService,
            TrackingOperationAccessRepository accessRepository,
            TrackingScopeService scopeService,
            TrackingAuditPersistenceService auditService,
            ObjectMapper objectMapper) {
        this.alertRepository = alertRepository;
        this.assignmentRepository = assignmentRepository;
        this.alertService = alertService;
        this.accessRepository = accessRepository;
        this.scopeService = scopeService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Page<TrackingAlertDto> list(
            UUID operationPlanId,
            TrackingAlertStatus status,
            Pageable pageable,
            Authentication authentication) {
        TrackingPrincipal principal = requireAccess(operationPlanId, authentication);
        Page<TrackingAlert> page;
        if (principal.hasRole("PARENT") || principal.hasRole("TOUR_OPERATOR_STAFF")) {
            Set<UUID> visible = scopeService.visibleAssignmentIds(authentication, operationPlanId);
            if (visible.isEmpty()) {
                return Page.empty(pageable);
            }
            page = status == null
                    ? alertRepository.findByOperationPlanIdAndAssignmentIdIn(operationPlanId, visible, pageable)
                    : alertRepository.findByOperationPlanIdAndAssignmentIdInAndStatus(
                            operationPlanId, visible, status, pageable);
        } else {
            page = status == null
                    ? alertRepository.findByOperationPlanId(operationPlanId, pageable)
                    : alertRepository.findByOperationPlanIdAndStatus(operationPlanId, status, pageable);
        }
        return page.map(value -> TrackingAlertDto.from(value, objectMapper));
    }

    @Transactional
    public TrackingAlertDto acknowledge(
            UUID operationPlanId,
            UUID alertId,
            Authentication authentication) {
        TrackingPrincipal principal = requireOperationalResponder(operationPlanId, authentication, false);
        TrackingAlert alert = requireAlert(operationPlanId, alertId);
        TrackingAlert saved = alertService.acknowledge(alert.getId(), principal.accountId());
        auditService.record(principal.accountId(), principal.role(), operationPlanId,
                null, null, alert.getAssignmentId(), TrackingAuditAction.ALERT_ACKNOWLEDGED,
                null, "ALLOWED", null);
        return TrackingAlertDto.from(saved, objectMapper);
    }

    @Transactional
    public TrackingAlertDto resolve(
            UUID operationPlanId,
            UUID alertId,
            String note,
            Authentication authentication) {
        TrackingPrincipal manager = requireOperationalResponder(operationPlanId, authentication, true);
        TrackingAlert alert = requireAlert(operationPlanId, alertId);
        TrackingAlert saved = alertService.resolve(alert.getId(), manager.accountId(), note);
        auditService.record(manager.accountId(), manager.role(), operationPlanId,
                null, null, alert.getAssignmentId(), TrackingAuditAction.ALERT_RESOLVED,
                note, "ALLOWED", null);
        return TrackingAlertDto.from(saved, objectMapper);
    }

    @Transactional
    public TrackingAlertDto sos(
            UUID operationPlanId,
            TrackingSosRequest request,
            Authentication authentication) {
        TrackingPrincipal guide = requireOperationalResponder(operationPlanId, authentication, false);
        if (!guide.hasRole("TOUR_GUIDE")) {
            throw denied("Only the assigned tour guide can trigger SOS");
        }
        if (!Boolean.TRUE.equals(request.confirmed())) {
            throw new AppException("TRK_SOS_CONFIRMATION_REQUIRED",
                    "SOS requires explicit hold-to-confirm confirmation", HttpStatus.BAD_REQUEST);
        }
        TrackerAssignment assignment = assignmentRepository.findById(request.assignmentId())
                .filter(TrackerAssignment::isActive)
                .filter(value -> operationPlanId.equals(value.getOperationPlanId()))
                .orElseThrow(() -> new AppException("TRK_ASSIGNMENT_NOT_FOUND",
                        "Active tracker assignment was not found", HttpStatus.NOT_FOUND));
        TrackingAlert alert = alertService.openOrUpdate(operationPlanId, assignment.getId(),
                assignment.getDevice().getId(), TrackingAlertType.SOS, TrackingAlertSeverity.CRITICAL,
                "Tour guide SOS", request.message() == null || request.message().isBlank()
                        ? "The tour guide triggered an emergency SOS."
                        : request.message().trim(),
                Map.of("source", "GUIDE", "actorAccountId", guide.accountId()), Instant.now());
        return TrackingAlertDto.from(alert, objectMapper);
    }

    private TrackingAlert requireAlert(UUID operationPlanId, UUID alertId) {
        return alertRepository.findById(alertId)
                .filter(value -> operationPlanId.equals(value.getOperationPlanId()))
                .orElseThrow(() -> new AppException("TRK_ALERT_NOT_FOUND",
                        "Tracking alert was not found", HttpStatus.NOT_FOUND));
    }

    private TrackingPrincipal requireAccess(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = TrackingPrincipal.from(authentication)
                .orElseThrow(() -> denied("Tracking scope denied"));
        if (!accessRepository.hasOperationAccess(principal, operationPlanId)) {
            throw denied("Account is not assigned to this operation");
        }
        return principal;
    }

    private TrackingPrincipal requireOperationalResponder(
            UUID operationPlanId,
            Authentication authentication,
            boolean managerOnly) {
        TrackingPrincipal principal = requireAccess(operationPlanId, authentication);
        if (managerOnly && !principal.hasRole("TOUR_MANAGER")) {
            throw denied("Tour manager role is required");
        }
        if (!managerOnly && !principal.hasRole("TOUR_MANAGER") && !principal.hasRole("TOUR_GUIDE")) {
            throw denied("Tour guide or tour manager role is required");
        }
        String duty = principal.hasRole("TOUR_MANAGER") ? "TOUR_MANAGER" : "TOUR_GUIDE";
        if (!accessRepository.hasActiveStaffDuty(principal.accountId(), operationPlanId, duty)) {
            throw denied("Responder is not assigned to this operation");
        }
        return principal;
    }

    private AppException denied(String message) {
        return new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, message, HttpStatus.FORBIDDEN);
    }
}
