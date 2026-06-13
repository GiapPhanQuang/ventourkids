package com.ktbms.iam.service;

import com.ktbms.iam.domain.entity.User;
import com.ktbms.iam.dto.request.UpdateProfileRequest;
import com.ktbms.iam.dto.response.ProfileResponse;
import com.ktbms.iam.exception.IamException;
import com.ktbms.iam.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.ktbms.iam.service.AuthService.sha256;
import static com.ktbms.iam.service.AuthService.normalizeEmail;
import static com.ktbms.iam.service.AuthService.normalizePhone;

/**
 * Profile service.
 * UC-AUTH-05: View own profile (BR-65: sensitive fields masked).
 * UC-AUTH-06: Update own profile (only allowed fields; role/status not editable).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserRepository  userRepository;
    private final AuditLogService auditLogService;
    private final com.ktbms.iam.security.AesEncryptionService aesEncryptionService;

    // ─────────────────────────────────────────────────────────────────────────
    // UC-AUTH-05  View Own Profile
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Return own profile with PII masked (BR-65).
     * Access is logged when policy requires.
     *
     * @throws IamException IAM-003 if user not found (should not happen for authenticated user)
     */
    @Transactional(readOnly = true)
    public ProfileResponse getOwnProfile(UUID actorUserId) {
        User user = userRepository.findById(actorUserId)
            .orElseThrow(IamException::accountNotFound);

        // Audit profile access (BR-65)
        auditLogService.log(
            AuditLogService.EVT_PROFILE_VIEWED,
            actorUserId, actorUserId,
            null, null, Map.of()
        );

        return toProfileResponse(user);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UC-AUTH-06  Update Own Profile
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Update allowed profile fields.
     * Disallowed fields (role, status, auth_provider) are silently ignored.
     *
     * @throws IamException IAM-001 if new email/phone already taken by another account
     */
    @Transactional
    public ProfileResponse updateOwnProfile(UUID actorUserId, UpdateProfileRequest req) {
        User user = userRepository.findById(actorUserId)
            .orElseThrow(IamException::accountNotFound);

        String newEmailHash      = null;
        String newEmailEncrypted = null;
        String newPhoneHash      = null;
        String newPhoneEncrypted = null;

        // Validate new email uniqueness
        if (StringUtils.hasText(req.email())) {
            newEmailHash = sha256(normalizeEmail(req.email()));
            if (!newEmailHash.equals(user.getEmailHash())
                && userRepository.existsByEmailHash(newEmailHash)) {
                throw IamException.duplicateIdentifier();
            }
            newEmailEncrypted = aesEncryptionService.encrypt(req.email());
        }

        // Validate new phone uniqueness
        if (StringUtils.hasText(req.phone())) {
            newPhoneHash = sha256(normalizePhone(req.phone()));
            if (!newPhoneHash.equals(user.getPhoneHash())
                && userRepository.existsByPhoneHash(newPhoneHash)) {
                throw IamException.duplicateIdentifier();
            }
            newPhoneEncrypted = aesEncryptionService.encrypt(req.phone());
        }

        userRepository.updateAllowedProfileFields(
            actorUserId,
            StringUtils.hasText(req.displayName()) ? req.displayName() : null,
            newEmailEncrypted,
            newEmailHash,
            newPhoneEncrypted,
            newPhoneHash,
            java.time.Instant.now()
        );

        // Reload updated record
        User updated = userRepository.findById(actorUserId)
            .orElseThrow(IamException::accountNotFound);

        auditLogService.log(
            AuditLogService.EVT_PROFILE_UPDATED,
            actorUserId, actorUserId,
            null, null,
            Map.of("updatedFields", resolveUpdatedFields(req))
        );

        return toProfileResponse(updated);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ─────────────────────────────────────────────────────────────────────────

    private ProfileResponse toProfileResponse(User user) {
        List<String> roles = user.getRoles().stream()
            .map(ur -> ur.getRole().getCode())
            .toList();

        return new ProfileResponse(
            user.getId(),
            user.getDisplayName(),
            maskEmail(aesEncryptionService.decrypt(user.getEmailEncrypted())),
            maskPhone(aesEncryptionService.decrypt(user.getPhoneEncrypted())),
            user.getStatus().name(),
            user.getAuthProvider().name(),
            roles,
            user.getCreatedAt(),
            user.getUpdatedAt()
        );
    }

    /** Mask email: show first 2 chars + domain partially. BR-65. */
    static String maskEmail(String email) {
        if (!StringUtils.hasText(email)) return null;
        int at = email.indexOf('@');
        if (at <= 2) return "**@**";
        return email.substring(0, 2) + "***" + email.substring(at);
    }

    /** Mask phone: show first 3 + last 2 digits only. BR-65. */
    static String maskPhone(String phone) {
        if (!StringUtils.hasText(phone)) return null;
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() < 5) return "***";
        return digits.substring(0, 3) + "****" + digits.substring(digits.length() - 2);
    }

    private List<String> resolveUpdatedFields(UpdateProfileRequest req) {
        List<String> fields = new java.util.ArrayList<>();
        if (StringUtils.hasText(req.displayName())) fields.add("displayName");
        if (StringUtils.hasText(req.email()))       fields.add("email");
        if (StringUtils.hasText(req.phone()))       fields.add("phone");
        return fields;
    }
}
