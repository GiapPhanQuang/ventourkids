package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.OperationCheckpointDto;
import com.ventourkids.features.tracking.dto.TrackingEtaDto;
import com.ventourkids.features.tracking.dto.TrackingSnapshotDto;
import com.ventourkids.features.tracking.entity.TrackingAlertStatus;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import com.ventourkids.features.tracking.repository.OperationCheckpointRepository;
import com.ventourkids.features.tracking.repository.TrackingEtaSnapshotRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class TrackingSnapshotService {
    private final TrackingScopeService scopeService;
    private final LocationSnapshotService locationService;
    private final OperationCheckpointRepository checkpointRepository;
    private final TrackingEtaSnapshotRepository etaRepository;
    private final TrackingAlertOperationService alertOperationService;
    private final TrackerAssignmentRepository assignmentRepository;
    private final TrackingAuditPersistenceService auditService;

    public TrackingSnapshotService(
            TrackingScopeService scopeService,
            LocationSnapshotService locationService,
            OperationCheckpointRepository checkpointRepository,
            TrackingEtaSnapshotRepository etaRepository,
            TrackingAlertOperationService alertOperationService,
            TrackerAssignmentRepository assignmentRepository,
            TrackingAuditPersistenceService auditService) {
        this.scopeService = scopeService;
        this.locationService = locationService;
        this.checkpointRepository = checkpointRepository;
        this.etaRepository = etaRepository;
        this.alertOperationService = alertOperationService;
        this.assignmentRepository = assignmentRepository;
        this.auditService = auditService;
    }

    public TrackingSnapshotDto snapshot(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = scopeService.principal(authentication)
                .filter(value -> scopeService.canViewOperationPlanLocations(authentication, operationPlanId))
                .orElseThrow(() -> new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED,
                        "Tracking operation scope denied", HttpStatus.FORBIDDEN));
        Set<UUID> visible = scopeService.visibleAssignmentIds(authentication, operationPlanId);
        assignmentRepository.findAllById(visible).stream()
                .filter(assignment -> assignment.getTargetType() == AssignmentTargetType.SELECTED_STUDENT)
                .forEach(assignment -> auditService.record(
                        principal.accountId(), principal.role(), operationPlanId,
                        AssignmentTargetType.SELECTED_STUDENT, assignment.getTargetId(), assignment.getId(),
                        TrackingAuditAction.VIEW_SELECTED_STUDENT_LAST_KNOWN,
                        "TRACKING_SNAPSHOT_SAFETY_VIEW", "ALLOWED", null));
        var locations = locationService.locationsForOperationPlan(operationPlanId, principal.role(), visible);
        var etas = etaRepository.findByAssignmentIdIn(visible).stream().map(TrackingEtaDto::from).toList();
        var checkpoints = checkpointRepository.findByOperationPlanIdOrderBySequenceNo(operationPlanId)
                .stream().map(OperationCheckpointDto::from).toList();
        var alerts = alertOperationService.list(operationPlanId, TrackingAlertStatus.OPEN,
                PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "lastOccurredAt")), authentication)
                .getContent();
        return new TrackingSnapshotDto(operationPlanId, Instant.now(), locations, etas, checkpoints, alerts);
    }
}
