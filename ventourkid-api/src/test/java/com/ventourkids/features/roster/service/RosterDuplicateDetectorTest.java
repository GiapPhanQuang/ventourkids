package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RosterDuplicateDetectorTest {
    private final BookingRosterStudentRepository bookingRosterStudentRepository = mock(BookingRosterStudentRepository.class);
    private final StudentIdentityService identityService = new StudentIdentityService();
    private final RosterDuplicateDetector detector = new RosterDuplicateDetector(
            identityService, bookingRosterStudentRepository);

    @Test
    void detectsDuplicateWithinSameFileByRosterIdentityHash() {
        UUID bookingId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        RosterRow row = row("S001");
        HashSet<String> seen = new HashSet<>();

        assertThat(detector.duplicateInFile(bookingId, schoolId, row, seen)).isEmpty();
        assertThat(detector.duplicateInFile(bookingId, schoolId, row, seen))
                .get()
                .extracting("code")
                .isEqualTo(RosterErrorCode.ROSTER_DUPLICATE_STUDENT);
    }

    @Test
    void detectsDuplicateAgainstExistingOperationPlanRosterByStudentCodeHash() {
        UUID operationPlanId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        String studentCodeHash = identityService.studentCodeHash(schoolId, row("S001"));
        when(bookingRosterStudentRepository.findFirstByOperationPlan_IdAndStudentCodeHashAndRosterStatus(
                operationPlanId, studentCodeHash, RosterStatus.ACTIVE))
                .thenReturn(Optional.of(mock(BookingRosterStudent.class)));

        assertThat(detector.duplicateInOperationPlan(operationPlanId, schoolId, row("S001")))
                .get()
                .extracting("code")
                .isEqualTo(RosterErrorCode.ROSTER_DUPLICATE_STUDENT);
    }

    @Test
    void allowsSameStudentCodeInDifferentOperationPlan() {
        UUID operationPlanId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();

        assertThat(detector.duplicateInOperationPlan(operationPlanId, schoolId, row("S001"))).isEmpty();
    }

    private RosterRow row(String studentCode) {
        return new RosterRow(2, "Student", studentCode, "", LocalDate.of(2015, 1, 1),
                "", "", "0901234567", "6A1", "");
    }
}
