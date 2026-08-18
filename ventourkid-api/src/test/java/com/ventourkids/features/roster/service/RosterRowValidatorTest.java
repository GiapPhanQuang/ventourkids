package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class RosterRowValidatorTest {
    private final RosterRowValidator validator = new RosterRowValidator();

    private RosterRow row(int rowNumber, String email, String phone, String fullName, String studentCode,
                          LocalDate dateOfBirth) {
        return new RosterRow(rowNumber, fullName, studentCode, "", dateOfBirth,
                "Nam", "", phone, email, "6A1", "", null, null, null, null, null);
    }

    @Test
    void returnsMissingFullNameError() {
        assertThat(validator.validate(row(2, "parent@example.com", "0901234567", "", "S001",
                LocalDate.of(2015, 1, 1)))).extracting("code")
                .contains(RosterErrorCode.ROSTER_REQUIRED_FIELD_MISSING);
    }

    @Test
    void returnsInvalidParentPhoneError() {
        assertThat(validator.validate(row(2, "parent@example.com", "abc", "Student", "S001",
                LocalDate.of(2015, 1, 1)))).extracting("code")
                .contains(RosterErrorCode.ROSTER_INVALID_PARENT_PHONE);
    }

    @Test
    void returnsFutureDateOfBirthError() {
        assertThat(validator.validate(row(2, "parent@example.com", "0901234567", "Student", "S001",
                LocalDate.now().plusDays(1)))).extracting("code")
                .contains(RosterErrorCode.ROSTER_INVALID_DATE_OF_BIRTH);
    }

    @Test
    void returnsMissingIdentityFallbackErrorWhenCodeAndFallbackAreMissing() {
        assertThat(validator.validate(row(2, "parent@example.com", "", "Student", "", null)))
                .extracting("code").contains(RosterErrorCode.ROSTER_MISSING_IDENTITY_FALLBACK);
    }

    @Test
    void allowsBlankStudentCodeAndGenderWhenCoreFieldsPresent() {
        assertThat(validator.validate(row(2, "parent@example.com", "0901234567", "Student", "",
                LocalDate.of(2015, 1, 1)))).isEmpty();
    }

    @Test
    void allowsBlankIdentityNumberWhenRequiredRowFieldsArePresent() {
        assertThat(validator.validate(row(2, "parent@example.com", "0901234567", "Student", "S001",
                LocalDate.of(2015, 1, 1)))).isEmpty();
    }

    @Test
    void returnsRequiredErrorForBlankParentEmailAtOriginalRow() {
        assertThat(validator.validate(row(7, "   ", "0901234567", "Student", "S001",
                LocalDate.of(2015, 1, 1))))
                .filteredOn(error -> error.code() == RosterErrorCode.ROSTER_PARENT_EMAIL_REQUIRED)
                .singleElement().satisfies(error -> assertThat(error.rowNumber()).isEqualTo(7));
    }

    @Test
    void returnsInvalidErrorForMalformedParentEmailAtOriginalRow() {
        assertThat(validator.validate(row(8, "abc@invalid", "0901234567", "Student", "S001",
                LocalDate.of(2015, 1, 1))))
                .filteredOn(error -> error.code() == RosterErrorCode.ROSTER_INVALID_PARENT_EMAIL)
                .singleElement().satisfies(error -> assertThat(error.rowNumber()).isEqualTo(8));
    }

    @Test
    void acceptsValidParentEmailWithoutEmailError() {
        assertThat(validator.validate(row(9, "parent@example.com", "0901234567", "Student", "S001",
                LocalDate.of(2015, 1, 1))))
                .noneMatch(error -> "parentEmail".equals(error.field()));
    }
}
