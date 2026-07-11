package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class RosterRowValidatorTest {
    private final RosterRowValidator validator = new RosterRowValidator();

    @Test
    void returnsMissingFullNameError() {
        RosterRow row = new RosterRow(2, "", "S001", "", LocalDate.of(2015, 1, 1),
                "Nam", "", "0901234567", "6A1", "");

        assertThat(validator.validate(row))
                .extracting("code")
                .contains(RosterErrorCode.ROSTER_REQUIRED_FIELD_MISSING);
    }

    @Test
    void returnsInvalidParentPhoneError() {
        RosterRow row = new RosterRow(2, "Student", "S001", "", LocalDate.of(2015, 1, 1),
                "Nam", "", "abc", "6A1", "");

        assertThat(validator.validate(row))
                .extracting("code")
                .contains(RosterErrorCode.ROSTER_INVALID_PARENT_PHONE);
    }

    @Test
    void returnsFutureDateOfBirthError() {
        RosterRow row = new RosterRow(2, "Student", "S001", "", LocalDate.now().plusDays(1),
                "Nam", "", "0901234567", "6A1", "");

        assertThat(validator.validate(row))
                .extracting("code")
                .contains(RosterErrorCode.ROSTER_INVALID_DATE_OF_BIRTH);
    }

    @Test
    void returnsMissingIdentityFallbackErrorWhenCodeAndFallbackAreMissing() {
        RosterRow row = new RosterRow(2, "Student", "", "", null,
                "Nam", "", "", "6A1", "");

        assertThat(validator.validate(row))
                .extracting("code")
                .contains(RosterErrorCode.ROSTER_MISSING_IDENTITY_FALLBACK);
    }

    @Test
    void returnsRequiredFieldErrorsWhenStudentCodeAndGenderAreBlank() {
        RosterRow row = new RosterRow(2, "Student", "", "", LocalDate.of(2015, 1, 1),
                "", "", "0901234567", "6A1", "");

        assertThat(validator.validate(row))
                .extracting("field")
                .contains("studentCode", "gender");
    }

    @Test
    void allowsBlankIdentityNumberWhenRequiredRowFieldsArePresent() {
        RosterRow row = new RosterRow(2, "Student", "S001", "", LocalDate.of(2015, 1, 1),
                "Nam", "", "0901234567", "6A1", "");

        assertThat(validator.validate(row)).isEmpty();
    }
}
