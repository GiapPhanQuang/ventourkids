package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.tracking.dto.OperationStaffAssignmentDto;
import com.ventourkids.features.tracking.dto.OperationStaffAssignmentRequest;
import com.ventourkids.features.tracking.entity.OperationStaffAssignment;
import com.ventourkids.features.tracking.repository.OperationStaffAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class TrackingStaffAssignmentService {
    private final OperationPlanRepository operationPlanRepository;
    private final OperationStaffAssignmentRepository staffRepository;
    private final AccountRoleAssignmentRepository accountRoleRepository;
    private final TrackingOperationAccessRepository accessRepository;

    public TrackingStaffAssignmentService(
            OperationPlanRepository operationPlanRepository,
            OperationStaffAssignmentRepository staffRepository,
            AccountRoleAssignmentRepository accountRoleRepository,
            TrackingOperationAccessRepository accessRepository) {
        this.operationPlanRepository = operationPlanRepository;
        this.staffRepository = staffRepository;
        this.accountRoleRepository = accountRoleRepository;
        this.accessRepository = accessRepository;
    }

    @Transactional
    public OperationStaffAssignmentDto claim(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = requireManager(authentication);
        operationPlanRepository.findLockedById(operationPlanId)
                .orElseThrow(() -> notFound("Operation plan was not found"));
        OperationStaffAssignment current = staffRepository
                .findFirstByOperationPlanIdAndDutyRoleAndStatus(operationPlanId, "TOUR_MANAGER", "ACTIVE")
                .orElse(null);
        if (current != null) {
            if (current.getAccountId().equals(principal.accountId())) {
                return OperationStaffAssignmentDto.from(current);
            }
            throw new AppException("TRK_OPERATION_ALREADY_CLAIMED",
                    "Operation plan already has a tour manager", HttpStatus.CONFLICT);
        }

        OperationStaffAssignment assignment = new OperationStaffAssignment();
        assignment.setOperationPlanId(operationPlanId);
        assignment.setAccountId(principal.accountId());
        assignment.setDutyRole("TOUR_MANAGER");
        assignment.setAssignedByAccountId(principal.accountId());
        assignment.setValidFrom(Instant.now());
        try {
            return OperationStaffAssignmentDto.from(staffRepository.saveAndFlush(assignment));
        } catch (DataIntegrityViolationException exception) {
            throw new AppException("TRK_OPERATION_ALREADY_CLAIMED",
                    "Operation plan was claimed concurrently", HttpStatus.CONFLICT);
        }
    }

    @Transactional
    public OperationStaffAssignmentDto assign(
            UUID operationPlanId,
            OperationStaffAssignmentRequest request,
            Authentication authentication) {
        TrackingPrincipal manager = requireAssignedManager(operationPlanId, authentication);
        if (!accountRoleRepository.existsByAccount_IdAndRole_Code(request.accountId(), request.dutyRole())) {
            throw new AppException("TRK_STAFF_ROLE_MISMATCH",
                    "Selected account does not have the requested duty role", HttpStatus.BAD_REQUEST);
        }
        if (request.validUntil() != null
                && !request.validUntil().isAfter(request.validFrom() == null ? Instant.now() : request.validFrom())) {
            throw new AppException("TRK_STAFF_VALIDITY_INVALID",
                    "validUntil must be after validFrom", HttpStatus.BAD_REQUEST);
        }
        OperationStaffAssignment existing = staffRepository
                .findByOperationPlanIdAndAccountIdAndDutyRoleAndStatus(
                        operationPlanId, request.accountId(), request.dutyRole(), "ACTIVE")
                .orElse(null);
        if (existing != null) {
            return OperationStaffAssignmentDto.from(existing);
        }
        OperationStaffAssignment assignment = new OperationStaffAssignment();
        assignment.setOperationPlanId(operationPlanId);
        assignment.setAccountId(request.accountId());
        assignment.setDutyRole(request.dutyRole());
        assignment.setAssignedByAccountId(manager.accountId());
        assignment.setValidFrom(request.validFrom());
        assignment.setValidUntil(request.validUntil());
        return OperationStaffAssignmentDto.from(staffRepository.save(assignment));
    }

    @Transactional(readOnly = true)
    public List<OperationStaffAssignmentDto> list(UUID operationPlanId, Authentication authentication) {
        requireAssignedManager(operationPlanId, authentication);
        return staffRepository.findByOperationPlanIdAndStatusOrderByDutyRole(operationPlanId, "ACTIVE")
                .stream().map(OperationStaffAssignmentDto::from).toList();
    }

    @Transactional
    public void unassign(UUID operationPlanId, UUID staffAssignmentId, Authentication authentication) {
        requireAssignedManager(operationPlanId, authentication);
        OperationStaffAssignment assignment = staffRepository.findById(staffAssignmentId)
                .filter(value -> operationPlanId.equals(value.getOperationPlanId()))
                .orElseThrow(() -> notFound("Staff assignment was not found"));
        if ("TOUR_MANAGER".equals(assignment.getDutyRole())) {
            throw new AppException("TRK_MANAGER_UNASSIGN_DENIED",
                    "The active manager cannot unassign their own claim", HttpStatus.CONFLICT);
        }
        assignment.setStatus("INACTIVE");
        assignment.setValidUntil(Instant.now());
        staffRepository.save(assignment);
    }

    private TrackingPrincipal requireManager(Authentication authentication) {
        return TrackingPrincipal.from(authentication)
                .filter(value -> value.hasRole("TOUR_MANAGER"))
                .orElseThrow(() -> denied("Tour manager role is required"));
    }

    private TrackingPrincipal requireAssignedManager(UUID operationPlanId, Authentication authentication) {
        TrackingPrincipal principal = requireManager(authentication);
        if (!accessRepository.hasActiveStaffDuty(principal.accountId(), operationPlanId, "TOUR_MANAGER")) {
            throw denied("Tour manager is not assigned to this operation plan");
        }
        return principal;
    }

    private AppException denied(String message) {
        return new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, message, HttpStatus.FORBIDDEN);
    }

    private AppException notFound(String message) {
        return new AppException("TRK_OPERATION_NOT_FOUND", message, HttpStatus.NOT_FOUND);
    }
}
