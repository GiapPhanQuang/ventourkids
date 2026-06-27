package com.ventourkids.features.identity.schoolregistration.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.*;
import com.ventourkids.features.identity.repository.*;
import com.ventourkids.features.identity.schoolregistration.dto.AdminRequestRevisionRequest;
import com.ventourkids.features.identity.schoolregistration.dto.AdminFinalRejectRequest;
import com.ventourkids.integration.email.EmailClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class AdminSchoolRepresentativeApprovalService {

    private final SchoolRepresentativeRegistrationRequestRepository requestRepository;
    private final AccountRepository accountRepository;
    private final SchoolRepository schoolRepository;
    private final RoleRepository roleRepository;
    private final AccountRoleAssignmentRepository roleAssignmentRepository;
    private final EmailClient emailClient;

    public AdminSchoolRepresentativeApprovalService(
            SchoolRepresentativeRegistrationRequestRepository requestRepository,
            AccountRepository accountRepository,
            SchoolRepository schoolRepository,
            RoleRepository roleRepository,
            AccountRoleAssignmentRepository roleAssignmentRepository,
            EmailClient emailClient) {
        this.requestRepository = requestRepository;
        this.accountRepository = accountRepository;
        this.schoolRepository = schoolRepository;
        this.roleRepository = roleRepository;
        this.roleAssignmentRepository = roleAssignmentRepository;
        this.emailClient = emailClient;
    }

    @Transactional
    public void approveRequest(UUID requestId, UUID adminId) {
        SchoolRepresentativeRegistrationRequest request = getRequestForApproval(requestId);

        // Update Request
        request.setStatus(RegistrationRequestStatus.APPROVED);
        request.setReviewedByAccountId(adminId);
        request.setReviewedAt(Instant.now());
        requestRepository.save(request);

        // Update Account
        Account account = request.getAccount();
        account.setStatus(AccountStatus.ACTIVE);
        accountRepository.save(account);

        // Update School
        School school = request.getSchool();
        school.setStatus(SchoolStatus.ACTIVE);
        schoolRepository.save(school);

        // Assign Role
        assignSystemRole(account, AccountRole.SCHOOL_REPRESENTATIVE);

        // Send Email
        try {
            emailClient.sendOtp(request.getProfile().getContactEmail(), "APPROVED_DUMMY_OTP");
            // In a real implementation, we would send an approval email instead of OTP.
            // Using existing methods for now as per constraints.
        } catch (Exception e) {
            // Log error, don't fail transaction
        }
    }

    @Transactional
    public void requestRevision(UUID requestId, AdminRequestRevisionRequest command, UUID adminId) {
        SchoolRepresentativeRegistrationRequest request = getRequestForApproval(requestId);

        request.setStatus(RegistrationRequestStatus.REVISION_REQUIRED);
        request.setRevisionReason(command.reason());
        request.setReviewedByAccountId(adminId);
        request.setReviewedAt(Instant.now());
        request.setLastRevisionRequestedAt(Instant.now());
        request.setRevisionCount(request.getRevisionCount() + 1);
        requestRepository.save(request);

        Account account = request.getAccount();
        account.setStatus(AccountStatus.REVISION_REQUIRED);
        accountRepository.save(account);

        // Send Email
        try {
            emailClient.sendOtp(request.getProfile().getContactEmail(), "REVISION_DUMMY");
        } catch (Exception e) {
            // Log error
        }
    }

    @Transactional
    public void finalReject(UUID requestId, AdminFinalRejectRequest command, UUID adminId) {
        SchoolRepresentativeRegistrationRequest request = getRequestForApproval(requestId);

        request.setStatus(RegistrationRequestStatus.FINAL_REJECTED);
        request.setFinalRejectionReason(command.reason());
        request.setReviewedByAccountId(adminId);
        request.setReviewedAt(Instant.now());
        requestRepository.save(request);

        Account account = request.getAccount();
        account.setStatus(AccountStatus.FINAL_REJECTED);
        accountRepository.save(account);

        School school = request.getSchool();
        school.setStatus(SchoolStatus.INACTIVE);
        schoolRepository.save(school);

        // Send Email
        try {
            emailClient.sendOtp(request.getProfile().getContactEmail(), "REJECTED_DUMMY");
        } catch (Exception e) {
            // Log error
        }
    }

    private SchoolRepresentativeRegistrationRequest getRequestForApproval(UUID requestId) {
        SchoolRepresentativeRegistrationRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new AppException("REQUEST_NOT_FOUND", "Request not found", HttpStatus.NOT_FOUND));

        if (request.getStatus() != RegistrationRequestStatus.PENDING_ADMIN_APPROVAL && 
            request.getStatus() != RegistrationRequestStatus.REVISION_REQUIRED) {
            throw new AppException("INVALID_STATE", "Request is not in a valid state for approval", HttpStatus.BAD_REQUEST);
        }

        return request;
    }

    private void assignSystemRole(Account account, AccountRole accountRole) {
        var role = roleRepository.findByCode(accountRole.name())
                .orElseThrow(() -> new AppException("AUTH_ROLE_CONFIG_MISSING", "System role is not configured", HttpStatus.INTERNAL_SERVER_ERROR));
        AccountRoleAssignment assignment = new AccountRoleAssignment();
        assignment.setAccount(account);
        assignment.setRole(role);
        assignment.setId(new AccountRoleId(account.getId(), role.getId()));
        roleAssignmentRepository.save(assignment);
    }
}
