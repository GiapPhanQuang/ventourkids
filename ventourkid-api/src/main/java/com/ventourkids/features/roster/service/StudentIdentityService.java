package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterRow;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

/**
 * Builds stable student identity keys without logging or exposing PII values.
 */
@Component
public class StudentIdentityService {
    /**
     * Returns the duplicate-detection key for an import row.
     *
     * @param schoolId school identifier
     * @param row      parsed row
     * @return stable non-PII key string
     */
    public String duplicateKey(UUID schoolId, RosterRow row) {
        if (!isBlank(row.studentCode())) {
            return "CODE:" + row.studentCode().trim().toUpperCase(Locale.ROOT);
        }
        if (!isBlank(row.identityNumber())) {
            return "IDENTITY:" + sha256(row.identityNumber().trim().toUpperCase(Locale.ROOT));
        }
        return "HASH:" + identityHash(schoolId, row);
    }

    public String studentCodeHash(UUID schoolId, RosterRow row) {
        if (isBlank(row.studentCode())) {
            return null;
        }
        return sha256(schoolId + "|CODE|" + row.studentCode().trim().toUpperCase(Locale.ROOT));
    }

    public String parentPhoneHash(UUID schoolId, String parentPhone) {
        String normalizedPhone = normalizePhoneForLookup(parentPhone);
        if (normalizedPhone.isBlank()) {
            return null;
        }
        return phoneLookupHash(normalizedPhone);
    }

    public String parentEmailHash(String parentEmail) {
        return emailLookupHash(parentEmail);
    }

    public String identityNumberHash(UUID schoolId, RosterRow row) {
        if (isBlank(row.identityNumber())) {
            return null;
        }
        return identityNumberHash(schoolId, row.identityNumber());
    }

    public String identityNumberHash(UUID schoolId, String identityNumber) {
        if (isBlank(identityNumber)) {
            return null;
        }
        return sha256(schoolId + "|IDENTITY_NUMBER|" + identityNumber.trim().toUpperCase(Locale.ROOT));
    }

    public String fallbackKeyHash(UUID operationPlanId, RosterRow row) {
        return fallbackKeyHash(operationPlanId, row.fullName(), row.dateOfBirth(), row.parentEmail());
    }

    public String fallbackKeyHash(UUID operationPlanId, String fullName, java.time.LocalDate dateOfBirth, String parentEmail) {
        String normalizedEmail = normalizeEmailForLookup(parentEmail);
        if (isBlank(fullName) || dateOfBirth == null || normalizedEmail.isBlank()) {
            return null;
        }
        String source = operationPlanId + "|"
                + normalize(fullName) + "|"
                + dateOfBirth + "|EMAIL|"
                + normalizedEmail;
        return sha256(source);
    }

    public String phoneLookupHash(String phoneNumber) {
        String normalizedPhone = normalizePhoneForLookup(phoneNumber);
        if (normalizedPhone.isBlank()) {
            return null;
        }
        return sha256("PARENT_PHONE|" + normalizedPhone);
    }

    public String emailLookupHash(String email) {
        String normalizedEmail = normalizeEmailForLookup(email);
        if (normalizedEmail.isBlank()) {
            return null;
        }
        return sha256("PARENT_EMAIL|" + normalizedEmail);
    }

    public String normalizeEmailForLookup(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    public String normalizePhoneForLookup(String value) {
        String digits = digits(value);
        if (digits.startsWith("00")) {
            digits = digits.substring(2);
        }
        if (digits.startsWith("84") && digits.length() >= 10) {
            digits = "0" + digits.substring(2);
        }
        return digits;
    }

    public String rosterIdentityHash(UUID operationPlanId, UUID schoolId, RosterRow row) {
        if (!isBlank(row.studentCode())) {
            return sha256(operationPlanId + "|CODE|" + row.studentCode().trim().toUpperCase(Locale.ROOT));
        }
        if (!isBlank(row.identityNumber())) {
            return sha256(operationPlanId + "|IDENTITY|" + row.identityNumber().trim().toUpperCase(Locale.ROOT));
        }
        String source = operationPlanId + "|"
                + schoolId + "|"
                + normalize(row.fullName()) + "|"
                + (row.dateOfBirth() == null ? "" : row.dateOfBirth()) + "|"
                + digits(row.parentPhone());
        return sha256(source);
    }

    /**
     * Stable non-PII key for accompanying adults within an operation plan.
     * Prefer phone when present; otherwise role + normalized name.
     */
    public String accompanyingIdentityHash(UUID operationPlanId,
                                           com.ventourkids.features.roster.entity.AccompanyingParticipantRole role,
                                           String fullName,
                                           String phone) {
        String normalizedPhone = normalizePhoneForLookup(phone);
        if (!normalizedPhone.isBlank()) {
            return sha256(operationPlanId + "|ACCOMPANYING|" + role.name() + "|PHONE|" + normalizedPhone);
        }
        return sha256(operationPlanId + "|ACCOMPANYING|" + role.name() + "|NAME|" + normalize(fullName));
    }

    public String accompanyingPhoneHash(String phone) {
        String normalizedPhone = normalizePhoneForLookup(phone);
        if (normalizedPhone.isBlank()) {
            return null;
        }
        return sha256("ACCOMPANYING_PHONE|" + normalizedPhone);
    }

    /**
     * Hashes fallback identity fields for database matching.
     *
     * @param schoolId school identifier
     * @param row      parsed row
     * @return SHA-256 identity hash
     */
    public String identityHash(UUID schoolId, RosterRow row) {
        if (!isBlank(row.identityNumber())) {
            return sha256(schoolId + "|IDENTITY|" + row.identityNumber().trim().toUpperCase(Locale.ROOT));
        }
        String source = schoolId + "|"
                + normalize(row.fullName()) + "|"
                + (row.dateOfBirth() == null ? "" : row.dateOfBirth()) + "|"
                + digits(row.parentPhone());
        return sha256(source);
    }

    /**
     * Hashes file bytes for duplicate upload detection.
     *
     * @param bytes file bytes
     * @return SHA-256 file hash
     */
    public String fileHash(byte[] bytes) {
        return sha256(bytes);
    }

    private String sha256(String source) {
        return sha256(source.getBytes(StandardCharsets.UTF_8));
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest digest = SHA256.get();
            digest.reset();
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static final ThreadLocal<MessageDigest> SHA256 = ThreadLocal.withInitial(() -> {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    });

    private String normalize(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    private String digits(String value) {
        return value == null ? "" : value.replaceAll("\\D", "");
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
