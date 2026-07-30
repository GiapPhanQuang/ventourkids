package com.ventourkids.features.attendance.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AttendanceDtoValidationTest {
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void startSessionRequiresPlanItemIdButAllowsLegacyTourAndCheckpointToBeOmitted() {
        StartAttendanceSessionRequest valid = new StartAttendanceSessionRequest(
                UUID.randomUUID(),
                null,
                null,
                "Điểm danh đầu tour",
                "CHECKPOINT",
                null,
                null);
        StartAttendanceSessionRequest missingPlanItem = new StartAttendanceSessionRequest(
                null,
                UUID.randomUUID(),
                null,
                "Điểm danh đầu tour",
                "CHECKPOINT",
                null,
                null);

        assertThat(validator.validate(valid)).isEmpty();
        assertThat(violatedProperties(missingPlanItem)).containsExactlyInAnyOrder("planItemId");
    }

    @Test
    void overrideRecordAllowsOneCharacterReasonBoundary() {
        OverrideAttendanceRecordRequest oneCharacterReason = new OverrideAttendanceRecordRequest(
                "PRESENT",
                "A",
                UUID.randomUUID());

        assertThat(validator.validate(oneCharacterReason)).isEmpty();
    }

    @Test
    void overrideRecordRejectsBlankReasonPartition() {
        OverrideAttendanceRecordRequest blankReason = new OverrideAttendanceRecordRequest(
                "PRESENT",
                " ",
                UUID.randomUUID());

        assertThat(violatedProperties(blankReason)).containsExactlyInAnyOrder("reason");
    }

    @Test
    void overrideRecordRejectsMissingFinalStatusPartition() {
        OverrideAttendanceRecordRequest missingStatus = new OverrideAttendanceRecordRequest(
                null,
                "Teacher confirmed",
                UUID.randomUUID());

        assertThat(violatedProperties(missingStatus)).containsExactlyInAnyOrder("finalStatus");
    }

    private Set<String> violatedProperties(Object request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(java.util.stream.Collectors.toSet());
    }
}
