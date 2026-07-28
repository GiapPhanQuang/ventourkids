package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.AccompanyingRow;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRowError;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Validates a parsed accompanying-adult row without exposing PII in error messages.
 */
@Component
public class AccompanyingRowValidator {
    public List<RosterRowError> validate(AccompanyingRow row) {
        List<RosterRowError> errors = new ArrayList<>();
        if (isBlank(row.fullName())) {
            errors.add(error(row, "fullName", RosterErrorCode.ROSTER_REQUIRED_FIELD_MISSING,
                    "Required field is missing"));
        }
        if (row.participantRole() == null) {
            errors.add(error(row, "participantRole", RosterErrorCode.ROSTER_INVALID_PARTICIPANT_ROLE,
                    "Participant role is invalid"));
        }
        if (isBlank(row.phone())) {
            errors.add(error(row, "phone", RosterErrorCode.ROSTER_REQUIRED_FIELD_MISSING,
                    "Required field is missing"));
        } else if (!row.phone().matches("^\\+?[0-9]{9,15}$")) {
            errors.add(error(row, "phone", RosterErrorCode.ROSTER_INVALID_ACCOMPANYING_PHONE,
                    "Accompanying phone format is invalid"));
        }
        // "+" cho phép — GVCN phụ trách nhiều lớp ghép ghi "1B+1C" (đúng định dạng tài liệu trường
        // gửi thật, xem roster_by_vehicle_mock.csv) chứ không chỉ 1 lớp đơn.
        if (!isBlank(row.assignedClassName()) && !row.assignedClassName().matches("^[\\p{L}0-9 ._+-]{1,80}$")) {
            errors.add(error(row, "assignedClassName", RosterErrorCode.ROSTER_INVALID_CLASS_NAME,
                    "Assigned class name is invalid"));
        }
        return errors;
    }

    private RosterRowError error(AccompanyingRow row, String field, RosterErrorCode code, String message) {
        return new RosterRowError(row.rowNumber(), field, code, message);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
