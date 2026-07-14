package com.ventourkids.management.account.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.common.validation.PasswordValidator;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.AccountRoleId;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.AuthProvider;
import com.ventourkids.features.identity.entity.Role;
import com.ventourkids.features.identity.entity.SalesStaffProfile;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.entity.TourManagerProfile;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AccountManagementService {
    private static final String INTERNAL_STAFF_TERMS_VERSION = "internal-staff-2026-06-22-v1";
    private static final EnumSet<AccountRole> STAFF_ROLES = EnumSet.of(
            AccountRole.SALES_STAFF,
            AccountRole.TOUR_MANAGER,
            AccountRole.TOUR_OPERATOR_STAFF,
            AccountRole.TOUR_GUIDE);

    private final AccountRepository accountRepository;
    private final RefreshTokenService refreshTokenService;
    private final AuditEventService auditEventService;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private final RoleRepository roleRepository;
    private final SalesStaffProfileRepository salesStaffProfileRepository;
    private final TourManagerProfileRepository tourManagerProfileRepository;
    private final TourOperatorStaffProfileRepository tourOperatorStaffProfileRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordValidator passwordValidator;
    private final PhoneNumberValidator phoneNumberValidator;

    public AccountManagementService(AccountRepository accountRepository,
                                    RefreshTokenService refreshTokenService,
                                    AuditEventService auditEventService,
                                    AccountRoleAssignmentRepository accountRoleAssignmentRepository,
                                    RoleRepository roleRepository,
                                    SalesStaffProfileRepository salesStaffProfileRepository,
                                    TourManagerProfileRepository tourManagerProfileRepository,
                                    TourOperatorStaffProfileRepository tourOperatorStaffProfileRepository,
                                    TourGuideProfileRepository tourGuideProfileRepository,
                                    PasswordEncoder passwordEncoder,
                                    PasswordValidator passwordValidator,
                                    PhoneNumberValidator phoneNumberValidator) {
        this.accountRepository = accountRepository;
        this.refreshTokenService = refreshTokenService;
        this.auditEventService = auditEventService;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
        this.roleRepository = roleRepository;
        this.salesStaffProfileRepository = salesStaffProfileRepository;
        this.tourManagerProfileRepository = tourManagerProfileRepository;
        this.tourOperatorStaffProfileRepository = tourOperatorStaffProfileRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordValidator = passwordValidator;
        this.phoneNumberValidator = phoneNumberValidator;
    }

    @Transactional(readOnly = true)
    public Page<AccountResponse> listAccounts(String keyword, AccountStatus status, AccountRole role, Pageable pageable) {
        Specification<Account> spec = (root, query, cb) -> cb.conjunction();
        if (keyword != null && !keyword.isBlank()) {
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("email")), "%" + keyword.toLowerCase() + "%"),
                    cb.like(cb.lower(root.get("fullName")), "%" + keyword.toLowerCase() + "%"),
                    cb.like(root.get("phoneNumber"), "%" + keyword + "%")
            ));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (role != null) {
            spec = spec.and((root, query, cb) -> {
                if (query == null) return cb.conjunction();
                var subquery = query.subquery(UUID.class);
                var subRoot = subquery.from(AccountRoleAssignment.class);
                subquery.select(subRoot.get("account").get("id"))
                        .where(cb.equal(subRoot.get("role").get("code"), role.name()));
                return root.get("id").in(subquery);
            });
        }

        return accountRepository.findAll(spec, pageable).map(account -> {
            List<String> roleCodes = accountRoleAssignmentRepository.findRoleCodesByAccountId(account.getId());
            List<AccountRole> roles = roleCodes.stream()
                    .map(code -> {
                        try {
                            return AccountRole.valueOf(code);
                        } catch (IllegalArgumentException e) {
                            return null;
                        }
                    })
                    .filter(r -> r != null)
                    .collect(Collectors.toList());
            return new AccountResponse(account.getId(), account.getPhoneNumber(), account.getEmail(),
                    account.getFullName(), roles, account.getStatus());
        });
    }

    @Transactional
    public StaffAccountResponse createStaffAccount(UUID adminId, CreateStaffAccountRequest request) {
        AccountRole role = request.role();
        validateStaffRole(role);

        String email = normalize(request.email());
        String phoneNumber = normalizePhone(request.phoneNumber());
        if (!StringUtils.hasText(email) && !StringUtils.hasText(phoneNumber)) {
            throw new AppException("IAM_IDENTIFIER_REQUIRED", "Either email or phone number is required",
                    HttpStatus.BAD_REQUEST);
        }
        if (StringUtils.hasText(email) && accountRepository.existsByEmailIgnoreCase(email)) {
            throw new AppException("AUTH_EMAIL_EXISTS", "Email already registered", HttpStatus.CONFLICT);
        }
        if (StringUtils.hasText(phoneNumber) && accountRepository.existsByPhoneNumber(phoneNumber)) {
            throw new AppException("AUTH_PHONE_EXISTS", "Phone number already registered", HttpStatus.CONFLICT);
        }

        passwordValidator.validate(request.password());

        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setEmail(email);
        account.setPhoneNumber(phoneNumber);
        account.setFullName(normalizeRequired(request.fullName()));
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setAuthProvider(AuthProvider.LOCAL);
        account.setStatus(AccountStatus.ACTIVE);
        account.setTermsAcceptedAt(Instant.now());
        account.setTermsVersion(INTERNAL_STAFF_TERMS_VERSION);
        Account saved = accountRepository.save(account);

        Role roleEntity = requireRole(role);
        AccountRoleAssignment assignment = new AccountRoleAssignment();
        assignment.setAccount(saved);
        assignment.setRole(roleEntity);
        assignment.setId(new AccountRoleId(saved.getId(), roleEntity.getId()));
        accountRoleAssignmentRepository.save(assignment);

        UUID staffProfileId = ensureStaffProfile(saved, role);
        auditEventService.write(adminId, saved.getId(), "STAFF_ACCOUNT_CREATED", role.name());
        return new StaffAccountResponse(saved.getId(), saved.getFullName(), saved.getEmail(), saved.getPhoneNumber(),
                role, staffProfileId, saved.getStatus());
    }

    @Transactional
    public AccountResponse lockAccount(UUID adminId, UUID targetAccountId, String reason) {
        Account target = accountRepository.findById(targetAccountId)
                .orElseThrow(() -> new AppException("AUTH_ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));

        if (target.getStatus() == AccountStatus.ANONYMIZED) {
            throw new AppException("IAM_ACCOUNT_ANONYMIZED", "Cannot modify anonymized account", HttpStatus.FORBIDDEN);
        }

        target.setStatus(AccountStatus.LOCKED);
        accountRepository.save(target);

        refreshTokenService.revokeAll(target);
        auditEventService.write(adminId, targetAccountId, "ACCOUNT_LOCKED", reason);
        return toResponse(target);
    }

    @Transactional
    public AccountResponse unlockAccount(UUID adminId, UUID targetAccountId, String reason) {
        Account target = accountRepository.findById(targetAccountId)
                .orElseThrow(() -> new AppException("AUTH_ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));

        if (target.getStatus() == AccountStatus.ANONYMIZED) {
            throw new AppException("IAM_ACCOUNT_ANONYMIZED", "Cannot modify anonymized account", HttpStatus.FORBIDDEN);
        }

        target.setStatus(AccountStatus.ACTIVE);
        accountRepository.save(target);

        auditEventService.write(adminId, targetAccountId, "ACCOUNT_UNLOCKED", reason);
        return toResponse(target);
    }

    @Transactional
    public AccountResponse changeRole(UUID adminId, UUID targetAccountId, AccountRole newRole) {
        Account target = accountRepository.findById(targetAccountId)
                .orElseThrow(() -> new AppException("AUTH_ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));

        if (target.getStatus() == AccountStatus.ANONYMIZED) {
            throw new AppException("IAM_ACCOUNT_ANONYMIZED", "Cannot modify anonymized account", HttpStatus.FORBIDDEN);
        }

        Role roleEntity = requireRole(newRole);

        accountRoleAssignmentRepository.deleteByAccount_Id(targetAccountId);

        AccountRoleAssignment newAssignment = new AccountRoleAssignment();
        newAssignment.setAccount(target);
        newAssignment.setRole(roleEntity);
        newAssignment.setId(new AccountRoleId(target.getId(), roleEntity.getId()));
        accountRoleAssignmentRepository.save(newAssignment);

        if (STAFF_ROLES.contains(newRole)) {
            ensureStaffProfile(target, newRole);
        }

        auditEventService.write(adminId, targetAccountId, "ROLE_CHANGED", newRole.name());
        return toResponse(target);
    }

    private void validateStaffRole(AccountRole role) {
        if (role == null || !STAFF_ROLES.contains(role)) {
            throw new AppException("IAM_STAFF_ROLE_INVALID",
                    "Role must be one of SALES_STAFF, TOUR_MANAGER, TOUR_OPERATOR_STAFF, TOUR_GUIDE",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private Role requireRole(AccountRole role) {
        return roleRepository.findByCode(role.name())
                .orElseThrow(() -> new AppException("IAM_ROLE_INVALID", "Invalid role specified",
                        HttpStatus.BAD_REQUEST));
    }

    private UUID ensureStaffProfile(Account account, AccountRole role) {
        return switch (role) {
            case SALES_STAFF -> salesStaffProfileRepository.findByAccount_Id(account.getId())
                    .map(SalesStaffProfile::getId)
                    .orElseGet(() -> {
                        SalesStaffProfile profile = new SalesStaffProfile();
                        profile.setId(UUID.randomUUID());
                        profile.setAccount(account);
                        return salesStaffProfileRepository.save(profile).getId();
                    });
            case TOUR_MANAGER -> tourManagerProfileRepository.findByAccount_Id(account.getId())
                    .map(TourManagerProfile::getId)
                    .orElseGet(() -> {
                        TourManagerProfile profile = new TourManagerProfile();
                        profile.setId(UUID.randomUUID());
                        profile.setAccount(account);
                        return tourManagerProfileRepository.save(profile).getId();
                    });
            case TOUR_OPERATOR_STAFF -> tourOperatorStaffProfileRepository.findByAccount_Id(account.getId())
                    .map(TourOperatorStaffProfile::getId)
                    .orElseGet(() -> {
                        TourOperatorStaffProfile profile = new TourOperatorStaffProfile();
                        profile.setId(UUID.randomUUID());
                        profile.setAccount(account);
                        return tourOperatorStaffProfileRepository.save(profile).getId();
                    });
            case TOUR_GUIDE -> tourGuideProfileRepository.findByAccount_Id(account.getId())
                    .map(TourGuideProfile::getId)
                    .orElseGet(() -> {
                        TourGuideProfile profile = new TourGuideProfile();
                        profile.setId(UUID.randomUUID());
                        profile.setAccount(account);
                        return tourGuideProfileRepository.save(profile).getId();
                    });
            default -> throw new AppException("IAM_STAFF_ROLE_INVALID", "Role does not require a staff profile",
                    HttpStatus.BAD_REQUEST);
        };
    }

    private String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String normalizePhone(String value) {
        return StringUtils.hasText(value) ? phoneNumberValidator.requireE164(value) : null;
    }

    private String normalizeRequired(String value) {
        return value == null ? null : value.trim();
    }

    private AccountResponse toResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getPhoneNumber(),
                account.getEmail(),
                account.getFullName(),
                resolveRoles(account.getId()),
                account.getStatus()
        );
    }

    private List<AccountRole> resolveRoles(UUID accountId) {
        return accountRoleAssignmentRepository.findRoleCodesByAccountId(accountId).stream()
                .map(code -> {
                    try {
                        return AccountRole.valueOf(code);
                    } catch (IllegalArgumentException e) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }
}
