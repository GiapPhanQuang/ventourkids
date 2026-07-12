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
        String digits = digits(parentPhone);
        if (digits.isBlank()) {
            return null;
        }
        return sha256(schoolId + "|PARENT_PHONE|" + digits);
    }

    public String rosterIdentityHash(UUID bookingId, UUID schoolId, RosterRow row) {
        if (!isBlank(row.studentCode())) {
            return sha256(bookingId + "|CODE|" + row.studentCode().trim().toUpperCase(Locale.ROOT));
        }
        if (!isBlank(row.identityNumber())) {
            return sha256(bookingId + "|IDENTITY|" + row.identityNumber().trim().toUpperCase(Locale.ROOT));
        }
        String source = bookingId + "|"
                + schoolId + "|"
                + normalize(row.fullName()) + "|"
                + (row.dateOfBirth() == null ? "" : row.dateOfBirth()) + "|"
                + digits(row.parentPhone());
        return sha256(source);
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
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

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
