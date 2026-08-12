package com.ventourkids.features.attendance.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.List;
import java.util.Map;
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
    void startSessionAcceptsEmptyGroupsAndVehicleScopeBoundary() {
        StartAttendanceSessionRequest vehicleScopedSession = new StartAttendanceSessionRequest(
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                "",
                null,
                List.of(),
                UUID.randomUUID());

        assertThat(validator.validate(vehicleScopedSession)).isEmpty();
    }

    @Test
    void overrideRecordAllowsMissingCheckpointBoundary() {
        OverrideAttendanceRecordRequest tourLevelOverride = new OverrideAttendanceRecordRequest(
                "ABSENT",
                "Student did not board assigned vehicle",
                null);

        assertThat(validator.validate(tourLevelOverride)).isEmpty();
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

    @Test
    void offlineSyncAcceptsRecordWithOptionalRecordedAtAndReason() {
        OfflineSyncRequest request = new OfflineSyncRequest(List.of(new OfflineSyncRequest.RecordItem(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "PRESENT",
                null,
                null)));

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void offlineSyncRejectsEmptyRecordsBoundary() {
        OfflineSyncRequest request = new OfflineSyncRequest(List.of());

        assertThat(violatedProperties(request)).containsExactlyInAnyOrder("syncPayload");
    }

    @Test
    void offlineSyncRejectsMissingNestedRequiredFields() {
        OfflineSyncRequest request = new OfflineSyncRequest(List.of(new OfflineSyncRequest.RecordItem(
                null,
                null,
                null,
                null,
                null,
                "Offline")));

        assertThat(violatedProperties(request)).containsExactlyInAnyOrder(
                "records[0].attendanceSessionId",
                "records[0].planItemId",
                "records[0].rosterStudentId",
                "records[0].finalStatus");
    }

    @Test
    void offlineSyncAcceptsGenericAttendanceCommand() {
        OfflineSyncRequest request = new OfflineSyncRequest(null, List.of(new OfflineSyncRequest.CommandItem(
                UUID.randomUUID(),
                "ATTENDANCE_MARK",
                null,
                null,
                null,
                Map.of(
                        "attendanceSessionId", UUID.randomUUID().toString(),
                        "planItemId", UUID.randomUUID().toString(),
                        "rosterStudentId", UUID.randomUUID().toString(),
                        "finalStatus", "PRESENT"))));

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void offlineSyncRejectsCommandMissingEnvelopeFields() {
        OfflineSyncRequest request = new OfflineSyncRequest(null, List.of(new OfflineSyncRequest.CommandItem(
                null,
                "",
                null,
                null,
                null,
                null)));

        assertThat(violatedProperties(request)).containsExactlyInAnyOrder(
                "commands[0].clientMutationId",
                "commands[0].type",
                "commands[0].payload");
    }

    private Set<String> violatedProperties(Object request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(java.util.stream.Collectors.toSet());
    }
}
