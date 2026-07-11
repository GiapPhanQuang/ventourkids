package com.ventourkids.features.schoolregistration.service;

import com.ventourkids.features.identity.entity.*;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.schoolregistration.dto.RegistrationRequestFilterDto;
import com.ventourkids.features.schoolregistration.dto.SchoolRepRegistrationDto;
import com.ventourkids.features.identity.repository.SchoolRepresentativeRegistrationRequestRepository;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.common.exception.AppException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminSchoolRepresentativeApprovalServiceTest {

    @Mock
    private SchoolRepresentativeRegistrationRequestRepository repository;

    @Mock
    private AccountRoleAssignmentRepository accountRoleAssignmentRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private AwsS3ProofDocumentStorageService storageService;

    @Mock
    private EmailClient emailClient;

    @InjectMocks
    private AdminSchoolRepresentativeApprovalServiceImpl service;

    private SchoolRepresentativeRegistrationRequest request;
    private Account account;
    private SchoolRepresentativeProfile profile;
    private School school;
    private Role schoolRepresentativeRole;
    private UUID requestId;
    private UUID adminId;

    @BeforeEach
    void setUp() {
        requestId = UUID.randomUUID();
        adminId = UUID.randomUUID();
        
        account = new Account();
        account.setId(UUID.randomUUID());
        account.setEmail("rep@test.com");
        account.setStatus(AccountStatus.ADMIN_APPROVAL_PENDING);

        profile = new SchoolRepresentativeProfile();
        profile.setAccount(account);
        profile.setFullName("John Doe");

        school = new School();
        school.setId(UUID.randomUUID());
        school.setName("Test School");
        school.setStatus(SchoolStatus.PENDING_VERIFICATION);
        profile.setSchool(school);

        schoolRepresentativeRole = new Role();
        schoolRepresentativeRole.setId(UUID.randomUUID());
        schoolRepresentativeRole.setCode(AccountRole.SCHOOL_REPRESENTATIVE.name());

        request = new SchoolRepresentativeRegistrationRequest();
        request.setId(requestId);
        request.setAccount(account);
        request.setProfile(profile);
        request.setSchool(school);
        request.setStatus(RegistrationRequestStatus.PENDING_ADMIN_APPROVAL);
    }

    @Test
    void approveRegistration_success_changesStatusAndSendsEmail() {
        when(repository.findById(requestId)).thenReturn(Optional.of(request));
        when(accountRoleAssignmentRepository.existsByAccount_IdAndRole_Code(
                account.getId(), AccountRole.SCHOOL_REPRESENTATIVE.name())).thenReturn(false);
        when(roleRepository.findByCode(AccountRole.SCHOOL_REPRESENTATIVE.name()))
                .thenReturn(Optional.of(schoolRepresentativeRole));

        service.approveRegistration(requestId, adminId);

        assertThat(request.getStatus()).isEqualTo(RegistrationRequestStatus.APPROVED);
        assertThat(request.getAccount().getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(request.getSchool().getStatus()).isEqualTo(SchoolStatus.ACTIVE);
        assertThat(request.getReviewedByAccountId()).isEqualTo(adminId);
        assertThat(request.getReviewedAt()).isNotNull();

        verify(repository).save(request);
        verify(accountRoleAssignmentRepository).save(any(AccountRoleAssignment.class));
        verify(emailClient).sendSchoolRepApproval(account.getEmail());
    }

    @Test
    void approveRegistration_skipsRoleInsertWhenAlreadyAssigned() {
        when(repository.findById(requestId)).thenReturn(Optional.of(request));
        when(accountRoleAssignmentRepository.existsByAccount_IdAndRole_Code(
                account.getId(), AccountRole.SCHOOL_REPRESENTATIVE.name())).thenReturn(true);

        service.approveRegistration(requestId, adminId);

        verify(accountRoleAssignmentRepository, never()).save(any(AccountRoleAssignment.class));
        verify(repository).save(request);
    }

    @Test
    void approveRegistration_fails_whenSchoolRepresentativeRoleMissing() {
        when(repository.findById(requestId)).thenReturn(Optional.of(request));
        when(roleRepository.findByCode(AccountRole.SCHOOL_REPRESENTATIVE.name())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.approveRegistration(requestId, adminId))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("School representative role is not configured");
    }

    @Test
    void approveRegistration_fails_whenNotInPendingStatus() {
        request.setStatus(RegistrationRequestStatus.APPROVED);
        when(repository.findById(requestId)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.approveRegistration(requestId, adminId))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Invalid account status");
    }

    @Test
    void requestRevision_success_changesStatusAndSetsReason() {
        when(repository.findById(requestId)).thenReturn(Optional.of(request));
        String reason = "Document is blurry";

        service.requestRevision(requestId, adminId, reason);

        assertThat(request.getStatus()).isEqualTo(RegistrationRequestStatus.REVISION_REQUIRED);
        assertThat(request.getAccount().getStatus()).isEqualTo(AccountStatus.REVISION_REQUIRED);
        assertThat(request.getRevisionReason()).isEqualTo(reason);
        assertThat(request.getReviewedByAccountId()).isEqualTo(adminId);

        verify(repository).save(request);
        verify(emailClient).sendSchoolRepRevisionRequest(account.getEmail(), reason);
    }

    @Test
    void rejectRegistration_success_changesStatusAndSetsReason() {
        when(repository.findById(requestId)).thenReturn(Optional.of(request));
        String reason = "Not authorized";

        service.rejectRegistration(requestId, adminId, reason);

        assertThat(request.getStatus()).isEqualTo(RegistrationRequestStatus.FINAL_REJECTED);
        assertThat(request.getAccount().getStatus()).isEqualTo(AccountStatus.FINAL_REJECTED);
        assertThat(request.getFinalRejectionReason()).isEqualTo(reason);
        assertThat(request.getReviewedByAccountId()).isEqualTo(adminId);

        verify(repository).save(request);
        verify(emailClient).sendSchoolRepRejection(account.getEmail(), reason);
    }

    @Test
    void getProofDocumentPresignedUrl_returnsUrl() {
        UUID documentId = UUID.randomUUID();
        DocumentMetadata mockMetadata = new DocumentMetadata();
        mockMetadata.setId(documentId);
        mockMetadata.setObjectKey("proofs/123.pdf");
        request.setProofDocument(mockMetadata);
        
        when(repository.findById(requestId)).thenReturn(Optional.of(request));
        when(storageService.generatePresignedGetUrl(documentId)).thenReturn("https://s3.url");

        String url = service.getProofDocumentPresignedUrl(requestId);

        assertThat(url).isEqualTo("https://s3.url");
    }

    @Test
    void getRegistrations_returnsPagedAndFilteredResults() {
        RegistrationRequestFilterDto filter = new RegistrationRequestFilterDto(
                RegistrationRequestStatus.PENDING_ADMIN_APPROVAL, null, null, null, null, null, null);
        Pageable pageable = Pageable.unpaged();

        when(repository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(request)));

        Page<SchoolRepRegistrationDto> result = service.getRegistrations(filter, pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).id()).isEqualTo(requestId);
    }
}
