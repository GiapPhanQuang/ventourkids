package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.dto.RosterRowError;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Validates a parsed roster row without exposing row PII in error messages.
 */
@Component
public class RosterRowValidator {
    private static final String PARENT_EMAIL_REGEX = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$";
    /**
     * Validates one parsed row.
     *
     * @param row parsed roster row
     * @return PII-safe row errors
     */
    public List<RosterRowError> validate(RosterRow row) {
        List<RosterRowError> errors = new ArrayList<>();
        if (isBlank(row.fullName())) {
            errors.add(error(row, "fullName", RosterErrorCode.ROSTER_REQUIRED_FIELD_MISSING,
                    "Required field is missing"));
        }
        if (isBlank(row.className())) {
            errors.add(error(row, "className", RosterErrorCode.ROSTER_CLASS_NAME_REQUIRED,
                    "Class name is required"));
        } else if (!row.className().matches("^[\\p{L}0-9 ._-]{1,80}$")) {
            errors.add(error(row, "className", RosterErrorCode.ROSTER_INVALID_CLASS_NAME,
                    "Class name is invalid"));
        }
        if (!isBlank(row.parentPhone()) && !row.parentPhone().matches("^\\+?[0-9]{9,15}$")) {
            errors.add(error(row, "parentPhone", RosterErrorCode.ROSTER_INVALID_PARENT_PHONE,
                    "Parent phone format is invalid"));
        }
        String parentEmail = row.parentEmail() == null ? null : row.parentEmail().trim();
        if (isBlank(parentEmail)) {
            errors.add(error(row, "parentEmail", RosterErrorCode.ROSTER_PARENT_EMAIL_REQUIRED,
                    "Parent email is required"));
        } else if (!parentEmail.matches(PARENT_EMAIL_REGEX)) {
            errors.add(error(row, "parentEmail", RosterErrorCode.ROSTER_INVALID_PARENT_EMAIL,
                    "Parent email format is invalid"));
        }
        if (row.dateOfBirth() != null
                && (row.dateOfBirth().isAfter(LocalDate.now()) || row.dateOfBirth().isBefore(LocalDate.of(1900, 1, 1)))) {
            errors.add(error(row, "dateOfBirth", RosterErrorCode.ROSTER_INVALID_DATE_OF_BIRTH,
                    "Date of birth is invalid"));
        }
        if (isBlank(row.studentCode()) && isBlank(row.identityNumber())
                && (row.dateOfBirth() == null || isBlank(row.parentPhone()))) {
            errors.add(error(row, "identity", RosterErrorCode.ROSTER_MISSING_IDENTITY_FALLBACK,
                    "Fallback identity fields are missing"));
        }
        return errors;
    }

    private RosterRowError error(RosterRow row, String field, RosterErrorCode code, String message) {
        return new RosterRowError(row.rowNumber(), field, code, message);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
