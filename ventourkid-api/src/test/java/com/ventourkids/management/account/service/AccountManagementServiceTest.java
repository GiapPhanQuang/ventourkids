package com.ventourkids.management.account.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.entity.TourOperatorStaffProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.RoleRepository;
import com.ventourkids.features.identity.repository.SalesStaffProfileRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.identity.repository.TourManagerProfileRepository;
import com.ventourkids.features.identity.repository.TourOperatorStaffProfileRepository;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.features.identity.service.RefreshTokenService;
import com.ventourkids.management.account.dto.CreateStaffAccountRequest;
import com.ventourkids.management.account.dto.StaffAccountResponse;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.common.validation.PasswordValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AccountManagementServiceTest {
    private AccountRepository accountRepository;
    private RefreshTokenService refreshTokenService;
    private AuditEventService auditEventService;
    private AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private RoleRepository roleRepository;
    private SalesStaffProfileRepository salesStaffProfileRepository;
    private TourManagerProfileRepository tourManagerProfileRepository;
    private TourOperatorStaffProfileRepository tourOperatorStaffProfileRepository;
    private TourGuideProfileRepository tourGuideProfileRepository;
    private PasswordEncoder passwordEncoder;
    private PasswordValidator passwordValidator;
    private PhoneNumberValidator phoneNumberValidator;
    private AccountManagementService service;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        refreshTokenService = mock(RefreshTokenService.class);
        auditEventService = mock(AuditEventService.class);
        accountRoleAssignmentRepository = mock(AccountRoleAssignmentRepository.class);
        roleRepository = mock(RoleRepository.class);
        salesStaffProfileRepository = mock(SalesStaffProfileRepository.class);
        tourManagerProfileRepository = mock(TourManagerProfileRepository.class);
        tourOperatorStaffProfileRepository = mock(TourOperatorStaffProfileRepository.class);
        tourGuideProfileRepository = mock(TourGuideProfileRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        passwordValidator = new PasswordValidator();
        phoneNumberValidator = new PhoneNumberValidator();
        service = new AccountManagementService(accountRepository, refreshTokenService, auditEventService,
                accountRoleAssignmentRepository, roleRepository, salesStaffProfileRepository,
                tourManagerProfileRepository, tourOperatorStaffProfileRepository, tourGuideProfileRepository,
                passwordEncoder, passwordValidator, phoneNumberValidator);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listAccountsWithPagination() {
        // IAM-ADM-TC-001
        Account acc = account(AccountStatus.ACTIVE);
        Page<Account> page = new PageImpl<>(List.of(acc));
        when(accountRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(acc.getId())).thenReturn(List.of("PARENT"));

        Page<AccountResponse> result = service.listAccounts("keyword", AccountStatus.ACTIVE, AccountRole.PARENT, PageRequest.of(0, 10));

        assertEquals(1, result.getTotalElements());
        assertEquals(AccountStatus.ACTIVE, result.getContent().get(0).status());
        assertTrue(result.getContent().get(0).roles().contains(AccountRole.PARENT));
    }

    @Test
    void lockActiveAccountRevokesSessionsAndWritesAudit() {
        // IAM-ADM-TC-003
        UUID actorId = UUID.randomUUID();
        Account target = account(AccountStatus.ACTIVE);
        when(accountRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(target.getId())).thenReturn(List.of("PARENT"));

        service.lockAccount(actorId, target.getId(), "policy violation");

        assertEquals(AccountStatus.LOCKED, target.getStatus());
        verify(refreshTokenService).revokeAll(target);
        verify(auditEventService).write(actorId, target.getId(), "ACCOUNT_LOCKED", "policy violation");
    }

    @Test
    void rejectAdminActionOnAnonymizedAccount() {
        // IAM-ADM-TC-004
        UUID actorId = UUID.randomUUID();
        Account target = account(AccountStatus.ANONYMIZED);
        when(accountRepository.findById(target.getId())).thenReturn(Optional.of(target));

        AppException ex = assertThrows(AppException.class, () -> service.unlockAccount(actorId, target.getId(), "reviewed"));
        assertEquals("IAM_ACCOUNT_ANONYMIZED", ex.getCode());

        ex = assertThrows(AppException.class, () -> service.lockAccount(actorId, target.getId(), "violation"));
        assertEquals("IAM_ACCOUNT_ANONYMIZED", ex.getCode());

        ex = assertThrows(AppException.class, () -> service.changeRole(actorId, target.getId(), AccountRole.TEACHER));
        assertEquals("IAM_ACCOUNT_ANONYMIZED", ex.getCode());

        verifyNoInteractions(refreshTokenService);
    }

    @Test
    void unlockLockedAccount() {
        // IAM-ADM-TC-005
        UUID actorId = UUID.randomUUID();
        Account target = account(AccountStatus.LOCKED);
        when(accountRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(target.getId())).thenReturn(List.of("PARENT"));

        service.unlockAccount(actorId, target.getId(), "reviewed");

        assertEquals(AccountStatus.ACTIVE, target.getStatus());
        verify(auditEventService).write(actorId, target.getId(), "ACCOUNT_UNLOCKED", "reviewed");
    }

    @Test
    void changeRoleUpdatesCanonicalRoleRelation() {
        // IAM-ADM-TC-006
        UUID adminId = UUID.randomUUID();
        Account target = account(AccountStatus.ACTIVE);
        Role teacherRole = new Role();
        teacherRole.setId(UUID.randomUUID());
        teacherRole.setCode("TEACHER");

        when(accountRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(roleRepository.findByCode("TEACHER")).thenReturn(Optional.of(teacherRole));
        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(target.getId())).thenReturn(List.of("TEACHER"));

        service.changeRole(adminId, target.getId(), AccountRole.TEACHER);

        verify(accountRoleAssignmentRepository).deleteByAccount_Id(target.getId());
        ArgumentCaptor<AccountRoleAssignment> captor = ArgumentCaptor.forClass(AccountRoleAssignment.class);
        verify(accountRoleAssignmentRepository).save(captor.capture());
        
        assertEquals(target, captor.getValue().getAccount());
        assertEquals(teacherRole, captor.getValue().getRole());
        verify(auditEventService).write(adminId, target.getId(), "ROLE_CHANGED", "TEACHER");
    }

    @Test
    void createTourOperatorStaffCreatesAccountRoleAndProfile() {
        UUID adminId = UUID.randomUUID();
        Role operatorRole = role(AccountRole.TOUR_OPERATOR_STAFF);
        UUID profileId = UUID.randomUUID();

        when(accountRepository.existsByEmailIgnoreCase("operator@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Temp@123456")).thenReturn("encoded");
        when(roleRepository.findByCode("TOUR_OPERATOR_STAFF")).thenReturn(Optional.of(operatorRole));
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(tourOperatorStaffProfileRepository.findByAccount_Id(any())).thenReturn(Optional.empty());
        when(tourOperatorStaffProfileRepository.save(any(TourOperatorStaffProfile.class))).thenAnswer(invocation -> {
            TourOperatorStaffProfile profile = invocation.getArgument(0);
            profile.setId(profileId);
            return profile;
        });

        StaffAccountResponse response = service.createStaffAccount(adminId,
                new CreateStaffAccountRequest("operator@example.com", null, "Tour Operator", "Temp@123456",
                        AccountRole.TOUR_OPERATOR_STAFF));

        assertEquals(AccountRole.TOUR_OPERATOR_STAFF, response.role());
        assertEquals(profileId, response.staffProfileId());
        assertEquals(AccountStatus.ACTIVE, response.status());

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(accountCaptor.capture());
        assertEquals("operator@example.com", accountCaptor.getValue().getEmail());
        assertEquals("encoded", accountCaptor.getValue().getPasswordHash());

        verify(accountRoleAssignmentRepository).save(any(AccountRoleAssignment.class));
        verify(tourOperatorStaffProfileRepository).save(any(TourOperatorStaffProfile.class));
        verify(auditEventService).write(adminId, response.accountId(), "STAFF_ACCOUNT_CREATED",
                "TOUR_OPERATOR_STAFF");
    }

    @Test
    void createStaffRejectsInvalidRole() {
        AppException ex = assertThrows(AppException.class, () -> service.createStaffAccount(UUID.randomUUID(),
                new CreateStaffAccountRequest("parent@example.com", null, "Parent", "Temp@123456",
                        AccountRole.PARENT)));

        assertEquals("IAM_STAFF_ROLE_INVALID", ex.getCode());
        verifyNoInteractions(accountRepository);
    }

    @Test
    void createStaffRejectsDuplicateEmail() {
        when(accountRepository.existsByEmailIgnoreCase("operator@example.com")).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> service.createStaffAccount(UUID.randomUUID(),
                new CreateStaffAccountRequest("operator@example.com", null, "Operator", "Temp@123456",
                        AccountRole.TOUR_OPERATOR_STAFF)));

        assertEquals("AUTH_EMAIL_EXISTS", ex.getCode());
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void createStaffNormalizesLocalPhoneBeforePersisting() {
        UUID adminId = UUID.randomUUID();
        Role guideRole = role(AccountRole.TOUR_GUIDE);
        com.ventourkids.features.identity.entity.TourGuideProfile profile =
                new com.ventourkids.features.identity.entity.TourGuideProfile();
        profile.setId(UUID.randomUUID());

        when(accountRepository.existsByPhoneNumber("+84901234567")).thenReturn(false);
        when(passwordEncoder.encode("Temp@123456")).thenReturn("encoded");
        when(roleRepository.findByCode("TOUR_GUIDE")).thenReturn(Optional.of(guideRole));
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(tourGuideProfileRepository.findByAccount_Id(any())).thenReturn(Optional.empty());
        when(tourGuideProfileRepository.save(any())).thenReturn(profile);

        service.createStaffAccount(adminId,
                new CreateStaffAccountRequest(null, "0901234567", "Tour Guide", "Temp@123456",
                        AccountRole.TOUR_GUIDE));

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(accountCaptor.capture());
        assertEquals("+84901234567", accountCaptor.getValue().getPhoneNumber());
        verify(accountRepository).existsByPhoneNumber("+84901234567");
    }

    @Test
    void accountNotFoundThrowsException() {
        // IAM-ADM-TC-008
        UUID accountId = UUID.randomUUID();
        when(accountRepository.findById(accountId)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.lockAccount(UUID.randomUUID(), accountId, "reason"));
        assertEquals("AUTH_ACCOUNT_NOT_FOUND", ex.getCode());
    }

    private Account account(AccountStatus status) {
        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setPhoneNumber("+84901234567");
        account.setEmail("parent@example.com");
        account.setFullName("Parent User");
        account.setPasswordHash("hash");
        account.setStatus(status);
        return account;
    }

    private Role role(AccountRole accountRole) {
        Role role = new Role();
        role.setId(UUID.randomUUID());
        role.setCode(accountRole.name());
        return role;
    }
}
