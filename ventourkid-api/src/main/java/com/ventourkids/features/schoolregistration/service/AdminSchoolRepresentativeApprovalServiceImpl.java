package com.ventourkids.features.schoolregistration.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.AccountRoleId;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.RegistrationRequestStatus;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.features.identity.entity.SchoolRepresentativeRegistrationRequest;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeRegistrationRequestRepository;
import com.ventourkids.features.schoolregistration.dto.RegistrationRequestFilterDto;
import com.ventourkids.features.schoolregistration.dto.SchoolRepRegistrationDto;
import com.ventourkids.features.schoolregistration.repository.RegistrationRequestSpecification;
import com.ventourkids.integration.email.EmailClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminSchoolRepresentativeApprovalServiceImpl implements AdminSchoolRepresentativeApprovalService {

    private final SchoolRepresentativeRegistrationRequestRepository repository;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private final RoleRepository roleRepository;
    private final AwsS3ProofDocumentStorageService storageService;
    private final EmailClient emailClient;

    @Override
    @Transactional(readOnly = true)
    public Page<SchoolRepRegistrationDto> getRegistrations(RegistrationRequestFilterDto filter, Pageable pageable) {
        return repository.findAll(RegistrationRequestSpecification.withFilter(filter), pageable)
                .map(req -> new SchoolRepRegistrationDto(
                        req.getId(),
                        req.getProfile() != null ? req.getProfile().getFullName() : null,
                        req.getProfile() != null && req.getProfile().getSchool() != null ? req.getProfile().getSchool().getName() : null,
                        req.getAccount() != null ? req.getAccount().getEmail() : null,
                        req.getAccount() != null ? req.getAccount().getPhoneNumber() : null,
                        req.getStatus(),
                        req.getCreatedAt(),
                        req.getProfile() != null ? req.getProfile().getPositionTitle() : null,
                        req.getProfile() != null ? req.getProfile().getDepartment() : null,
                        req.getProfile() != null ? req.getProfile().getParticipationReason() : null,
                        req.getSchool() != null ? req.getSchool().getAddressLine() : null,
                        req.getSchool() != null ? req.getSchool().getPhone() : null,
                        req.getSchool() != null ? req.getSchool().getEmail() : null,
                        req.getSchool() != null ? req.getSchool().getWebsiteUrl() : null,
                        req.getSchool() != null ? req.getSchool().getStatus() : null,
                        req.isExistingSchoolSelected()
                ));
    }

    @Override
    @Transactional(readOnly = true)
    public String getProofDocumentPresignedUrl(UUID requestId) {
        SchoolRepresentativeRegistrationRequest request = repository.findById(requestId)
                .orElseThrow(() -> new AppException("IAM-005", "Account not found", HttpStatus.NOT_FOUND));
                
        if (request.getProofDocument() == null) {
            throw new AppException("IAM-005", "Proof document not found", HttpStatus.NOT_FOUND);
        }
        return storageService.generatePresignedGetUrl(request.getProofDocument().getId());
    }

    @Override
    @Transactional
    public void approveRegistration(UUID requestId, UUID adminId) {
        SchoolRepresentativeRegistrationRequest request = getRequestInStatus(requestId, RegistrationRequestStatus.PENDING_ADMIN_APPROVAL);

        request.setStatus(RegistrationRequestStatus.APPROVED);
        request.getAccount().setStatus(AccountStatus.ACTIVE);
        if (request.getSchool() != null && request.getSchool().getStatus() == SchoolStatus.PENDING_VERIFICATION) {
            request.getSchool().setStatus(SchoolStatus.ACTIVE);
        }
        request.setReviewedByAccountId(adminId);
        request.setReviewedAt(Instant.now());
        assignSchoolRepresentativeRole(request);

        repository.save(request);
        
        if (request.getAccount() != null && request.getAccount().getEmail() != null) {
            emailClient.sendSchoolRepApproval(request.getAccount().getEmail());
        }
    }

    @Override
    @Transactional
    public void requestRevision(UUID requestId, UUID adminId, String reviewerNotes) {
        SchoolRepresentativeRegistrationRequest request = getRequestInStatus(requestId, RegistrationRequestStatus.PENDING_ADMIN_APPROVAL);

        request.setStatus(RegistrationRequestStatus.REVISION_REQUIRED);
        request.getAccount().setStatus(AccountStatus.REVISION_REQUIRED);
        request.setRevisionReason(reviewerNotes);
        request.setReviewedByAccountId(adminId);
        request.setReviewedAt(Instant.now());

        repository.save(request);

        if (request.getAccount() != null && request.getAccount().getEmail() != null) {
            emailClient.sendSchoolRepRevisionRequest(request.getAccount().getEmail(), reviewerNotes);
        }
    }

    @Override
    @Transactional
    public void rejectRegistration(UUID requestId, UUID adminId, String reason) {
        SchoolRepresentativeRegistrationRequest request = getRequestInStatus(requestId, RegistrationRequestStatus.PENDING_ADMIN_APPROVAL);

        request.setStatus(RegistrationRequestStatus.FINAL_REJECTED);
        request.getAccount().setStatus(AccountStatus.FINAL_REJECTED);
        request.setFinalRejectionReason(reason);
        request.setReviewedByAccountId(adminId);
        request.setReviewedAt(Instant.now());

        repository.save(request);

        if (request.getAccount() != null && request.getAccount().getEmail() != null) {
            emailClient.sendSchoolRepRejection(request.getAccount().getEmail(), reason);
        }
    }

    private SchoolRepresentativeRegistrationRequest getRequestInStatus(UUID id, RegistrationRequestStatus status) {
        SchoolRepresentativeRegistrationRequest request = repository.findById(id)
                .orElseThrow(() -> new AppException("IAM-005", "Account not found", HttpStatus.NOT_FOUND));
        if (request.getStatus() != status) {
            throw new AppException("IAM-006", "Invalid account status", HttpStatus.BAD_REQUEST);
        }
        return request;
    }

    private void assignSchoolRepresentativeRole(SchoolRepresentativeRegistrationRequest request) {
        if (request.getAccount() == null || request.getAccount().getId() == null) {
            throw new AppException("IAM-005", "Account not found", HttpStatus.NOT_FOUND);
        }

        if (accountRoleAssignmentRepository.existsByAccount_IdAndRole_Code(
                request.getAccount().getId(), AccountRole.SCHOOL_REPRESENTATIVE.name())) {
            return;
        }
        Role role = roleRepository.findByCode(AccountRole.SCHOOL_REPRESENTATIVE.name())
                .orElseThrow(() -> new AppException("IAM_ROLE_CONFIG_MISSING",
                        "School representative role is not configured",
                        HttpStatus.INTERNAL_SERVER_ERROR));
        AccountRoleAssignment assignment = new AccountRoleAssignment();
        assignment.setAccount(request.getAccount());
        assignment.setRole(role);
        assignment.setId(new AccountRoleId(request.getAccount().getId(), role.getId()));
        accountRoleAssignmentRepository.save(assignment);
    }
}
