package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.OperationTrackingPolicyDto;
import com.ventourkids.features.tracking.dto.UpdateTrackingPolicyRequest;
import com.ventourkids.features.tracking.entity.OperationTrackingPolicy;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import com.ventourkids.features.tracking.repository.OperationCheckpointRepository;
import com.ventourkids.features.tracking.repository.OperationTrackingPolicyRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OperationTrackingPolicyService {
    private final OperationTrackingPolicyRepository policyRepository;
    private final OperationCheckpointRepository checkpointRepository;
    private final TrackingOperationAccessRepository accessRepository;
    private final TrackingAuditPersistenceService auditService;

    public OperationTrackingPolicyService(
            OperationTrackingPolicyRepository policyRepository,
            OperationCheckpointRepository checkpointRepository,
            TrackingOperationAccessRepository accessRepository,
            TrackingAuditPersistenceService auditService) {
        this.policyRepository = policyRepository;
        this.checkpointRepository = checkpointRepository;
        this.accessRepository = accessRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public OperationTrackingPolicyDto get(UUID operationPlanId, Authentication authentication) {
        requireManager(operationPlanId, authentication);
        return OperationTrackingPolicyDto.from(policyRepository.findById(operationPlanId)
                .orElseGet(() -> defaultPolicy(operationPlanId)));
    }

    @Transactional
    public OperationTrackingPolicyDto update(
            UUID operationPlanId,
            UpdateTrackingPolicyRequest request,
            Authentication authentication) {
        TrackingPrincipal manager = requireManager(operationPlanId, authentication);
        if (request.offlineSeconds() <= request.staleSeconds()) {
            throw new AppException("TRK_POLICY_THRESHOLD_INVALID",
                    "Offline threshold must be greater than stale threshold", HttpStatus.BAD_REQUEST);
        }
        OperationTrackingPolicy policy = policyRepository.findById(operationPlanId)
                .orElseGet(() -> defaultPolicy(operationPlanId));
        policy.setStaleSeconds(request.staleSeconds());
        policy.setOfflineSeconds(request.offlineSeconds());
        policy.setStopSeconds(request.stopSeconds());
        policy.setSpeedLimitKph(request.speedLimitKph());
        policy.setCheckpointRadiusMeters(request.checkpointRadiusMeters());
        policy.setSchoolRadiusMeters(request.schoolRadiusMeters());
        policy.setSelectedStudentRadiusMeters(request.selectedStudentRadiusMeters());
        policy.setEtaDelayMinutes(request.etaDelayMinutes());
        policy.setUpdatedByAccountId(manager.accountId());
        OperationTrackingPolicy saved = policyRepository.save(policy);

        checkpointRepository.findByOperationPlanIdOrderBySequenceNo(operationPlanId).forEach(checkpoint -> {
            checkpoint.setRadiusMeters(checkpoint.getCheckpointType().startsWith("SCHOOL_")
                    ? request.schoolRadiusMeters() : request.checkpointRadiusMeters());
            checkpointRepository.save(checkpoint);
        });
        auditService.record(manager.accountId(), manager.role(), operationPlanId, null, operationPlanId, null,
                TrackingAuditAction.TRACKING_POLICY_UPDATED, "SAFETY_THRESHOLD_UPDATE", "ALLOWED", null);
        return OperationTrackingPolicyDto.from(saved);
    }

    private OperationTrackingPolicy defaultPolicy(UUID operationPlanId) {
        OperationTrackingPolicy policy = new OperationTrackingPolicy();
        policy.setOperationPlanId(operationPlanId);
        return policy;
    }

    private TrackingPrincipal requireManager(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = TrackingPrincipal.from(authentication)
                .filter(value -> value.hasRole("TOUR_MANAGER"))
                .orElseThrow(() -> denied("Tour manager role is required"));
        if (!accessRepository.hasActiveStaffDuty(principal.accountId(), operationPlanId, "TOUR_MANAGER")) {
            throw denied("Tour manager is not assigned to this operation");
        }
        return principal;
    }

    private AppException denied(String message) {
        return new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, message, HttpStatus.FORBIDDEN);
    }
}
