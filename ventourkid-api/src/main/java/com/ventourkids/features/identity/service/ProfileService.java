package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.dto.AccountResponse;
import com.ventourkids.features.identity.dto.ProfileUpdateRequest;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.entity.ParentProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import com.ventourkids.features.identity.repository.ParentProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class ProfileService {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final AccountRepository accountRepository;
    private final AuditEventService auditEventService;
    private final AccountRoleAssignmentRepository accountRoleAssignmentRepository;
    private final PhoneNumberValidator phoneNumberValidator;
    private final ParentProfileRepository parentProfileRepository;

    public ProfileService(
            AccountRepository accountRepository,
            AuditEventService auditEventService,
            AccountRoleAssignmentRepository accountRoleAssignmentRepository,
            PhoneNumberValidator phoneNumberValidator,
            ParentProfileRepository parentProfileRepository) {
        this.accountRepository = accountRepository;
        this.auditEventService = auditEventService;
        this.accountRoleAssignmentRepository = accountRoleAssignmentRepository;
        this.phoneNumberValidator = phoneNumberValidator;
        this.parentProfileRepository = parentProfileRepository;
    }

    @Transactional(readOnly = true)
    public AccountResponse getOwnProfile(UUID accountId) {
        return toResponse(requireAccount(accountId));
    }

    @Transactional
    public AccountResponse updateOwnProfile(UUID accountId, ProfileUpdateRequest request) {
        Account account = requireAccount(accountId);
        boolean changed = false;

        if (request.fullName() != null) {
            String fullName = normalizeFullName(request.fullName());
            account.setFullName(fullName);
            changed = true;
        }

        if (request.email() != null) {
            String email = normalizeOptionalEmail(request.email());
            if (StringUtils.hasText(email)
                    && !email.equalsIgnoreCase(account.getEmail())
                    && accountRepository.existsByEmailIgnoreCase(email)) {
                throw new AppException("AUTH_EMAIL_EXISTS", "Email already registered", HttpStatus.CONFLICT);
            }
            account.setEmail(email);
            changed = true;
        }

        if (request.phoneNumber() != null) {
            if (applyPhoneNumberUpdate(accountId, account, request.phoneNumber())) {
                changed = true;
            }
        }

        if (changed) {
            auditEventService.write(accountId, accountId, "PROFILE_UPDATED", "Own profile updated");
        }
        ensureParentProfileIfParent(account);
        return toResponse(account);
    }

    private Account requireAccount(UUID accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("AUTH_ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));
    }

    private String normalizeFullName(String fullName) {
        String value = fullName == null ? "" : fullName.trim();
        if (!StringUtils.hasText(value)) {
            throw new AppException("VALIDATION_FAILED", "Full name is required", HttpStatus.BAD_REQUEST);
        }
        if (value.length() > 120) {
            throw new AppException("VALIDATION_FAILED", "Full name must be at most 120 characters", HttpStatus.BAD_REQUEST);
        }
        return value;
    }

    private String normalizeOptionalEmail(String email) {
        String value = email == null ? "" : email.trim();
        if (!StringUtils.hasText(value)) {
            return null;
        }
        if (value.length() > 254 || !EMAIL_PATTERN.matcher(value).matches()) {
            throw new AppException("VALIDATION_FAILED", "Email is invalid", HttpStatus.BAD_REQUEST);
        }
        return value.toLowerCase();
    }

    private String normalizeOptionalPhone(String phoneNumber) {
        String value = phoneNumber == null ? "" : phoneNumber.trim();
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return phoneNumberValidator.requireE164(value);
    }

    /**
     * @return true when the account phone number was updated
     */
    private boolean applyPhoneNumberUpdate(UUID accountId, Account account, String rawPhoneNumber) {
        String phoneNumber = normalizeOptionalPhone(rawPhoneNumber);
        String currentPhone = account.getPhoneNumber();
        if (java.util.Objects.equals(phoneNumber, currentPhone)) {
            return false;
        }
        if (hasParentRole(accountId)) {
            throw new AppException(
                    "PROFILE_PARENT_PHONE_LOCKED",
                    "Parent phone number cannot be changed via profile. Contact school or tour coordinator.",
                    HttpStatus.FORBIDDEN);
        }
        if (StringUtils.hasText(phoneNumber) && accountRepository.existsByPhoneNumber(phoneNumber)) {
            throw new AppException("AUTH_PHONE_EXISTS", "Phone number already registered", HttpStatus.CONFLICT);
        }
        account.setPhoneNumber(phoneNumber);
        return true;
    }

    private boolean hasParentRole(UUID accountId) {
        return accountRoleAssignmentRepository.findRoleCodesByAccountId(accountId)
                .contains(AccountRole.PARENT.name());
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

    private void ensureParentProfileIfParent(Account account) {
        List<String> roleCodes = accountRoleAssignmentRepository.findRoleCodesByAccountId(account.getId());
        if (!roleCodes.contains(AccountRole.PARENT.name())
                || parentProfileRepository.findByAccount_Id(account.getId()).isPresent()) {
            return;
        }
        ParentProfile profile = new ParentProfile();
        profile.setAccount(account);
        parentProfileRepository.save(profile);
    }
}
