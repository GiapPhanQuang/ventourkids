package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterImportRequest;
import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.dto.RosterRowError;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.entity.SchoolClass;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.repository.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RosterImportServiceTest {
    private final FileUploadSecurityValidator fileValidator = new FileUploadSecurityValidator();
    private final RosterFileParser parser = mock(RosterFileParser.class);
    private final StudentIdentityService identityService = new StudentIdentityService();
    private final BookingRepository bookingRepository = mock(BookingRepository.class);
    private final RosterImportBatchService batchService = mock(RosterImportBatchService.class);
    private final RosterRowValidator rowValidator = mock(RosterRowValidator.class);
    private final RosterDuplicateDetector duplicateDetector = mock(RosterDuplicateDetector.class);
    private final SchoolClassService schoolClassService = mock(SchoolClassService.class);
    private final StudentUpsertService studentUpsertService = mock(StudentUpsertService.class);
    private final StudentClassMembershipService membershipService = mock(StudentClassMembershipService.class);
    private final BookingRosterService bookingRosterService = mock(BookingRosterService.class);
    private final RosterAuditService auditService = mock(RosterAuditService.class);
    private final RosterAuthorizationService authorizationService = mock(RosterAuthorizationService.class);
    private RosterImportService service;

    @BeforeEach
    void setUp() {
        service = new RosterImportService(fileValidator, parser, identityService, bookingRepository, batchService, rowValidator,
                duplicateDetector, schoolClassService, studentUpsertService, membershipService, bookingRosterService,
                auditService, authorizationService);
        when(authorizationService.canImportRosterForBooking(any(), any(), any())).thenReturn(true);
    }

    @Test
    void persistsValidRowsAndReturnsSuccess() {
        UUID bookingId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        RosterRow row = row("S001");
        Booking booking = new Booking(bookingId, schoolId, "2026-2027");
        RosterImportBatch batch = new RosterImportBatch(booking, schoolId, UUID.randomUUID(), "roster.csv", "hash");
        SchoolClass schoolClass = new SchoolClass(schoolId, "2026-2027", "6A1", "6A1");
        Student student = new Student(schoolId, "S001", "Student", LocalDate.of(2015, 1, 1),
                null, null, "0901234567", "hash");
        when(parser.parse(any())).thenReturn(List.of(row));
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(batchService.createStartedBatch(any(), any(), any(), any(), any())).thenReturn(batch);
        when(schoolClassService.findOrCreateClass(any(), any(), any()))
                .thenReturn(new SchoolClassService.SchoolClassResult(schoolClass, true));
        when(studentUpsertService.upsert(any(), any())).thenReturn(student);
        when(membershipService.createOrReuse(any(), any(), any(), any(), any()))
                .thenReturn(StudentClassMembershipService.MembershipResult.success(null, true));
        when(schoolClassService.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(batchService.complete(any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(invocation -> {
                    batch.complete(invocation.getArgument(1), invocation.getArgument(2), invocation.getArgument(3),
                            invocation.getArgument(4), invocation.getArgument(5), invocation.getArgument(6));
                    return batch;
                });

        RosterImportResponse response = service.importRoster(request(bookingId, schoolId));

        assertThat(response.status()).isEqualTo(RosterImportStatus.SUCCESS);
        assertThat(response.successCount()).isEqualTo(1);
        assertThat(response.createdClasses()).isEqualTo(1);
        verify(bookingRosterService).createLinks(any());
    }

    @Test
    void persistsValidRowsAndReturnsPartialSuccessWhenSomeRowsFail() {
        UUID bookingId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        RosterRow valid = row("S001");
        RosterRow invalid = new RosterRow(3, "", "", "", null, "", "", "", "", "");
        Booking booking = new Booking(bookingId, schoolId, "2026-2027");
        RosterImportBatch batch = new RosterImportBatch(booking, schoolId, UUID.randomUUID(), "roster.csv", "hash");
        SchoolClass schoolClass = new SchoolClass(schoolId, "2026-2027", "6A1", "6A1");
        Student student = new Student(schoolId, "S001", "Student", LocalDate.of(2015, 1, 1),
                null, null, "0901234567", "hash");
        when(parser.parse(any())).thenReturn(List.of(valid, invalid));
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(batchService.createStartedBatch(any(), any(), any(), any(), any())).thenReturn(batch);
        when(rowValidator.validate(valid)).thenReturn(List.of());
        when(rowValidator.validate(invalid)).thenReturn(List.of(new RosterRowError(
                3, "fullName", RosterErrorCode.ROSTER_REQUIRED_FIELD_MISSING, "Required field is missing")));
        when(schoolClassService.findOrCreateClass(any(), any(), any()))
                .thenReturn(new SchoolClassService.SchoolClassResult(schoolClass, false));
        when(studentUpsertService.upsert(any(), any())).thenReturn(student);
        when(membershipService.createOrReuse(any(), any(), any(), any(), any()))
                .thenReturn(StudentClassMembershipService.MembershipResult.success(null, true));
        when(schoolClassService.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(batchService.complete(any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(invocation -> {
                    batch.complete(invocation.getArgument(1), invocation.getArgument(2), invocation.getArgument(3),
                            invocation.getArgument(4), invocation.getArgument(5), invocation.getArgument(6));
                    return batch;
                });

        RosterImportResponse response = service.importRoster(request(bookingId, schoolId));

        assertThat(response.status()).isEqualTo(RosterImportStatus.PARTIAL_SUCCESS);
        assertThat(response.successCount()).isEqualTo(1);
        assertThat(response.failedCount()).isEqualTo(1);
    }

    @Test
    void allInvalidRowsThrowRosterImportExceptionWithFailedStatus() {
        UUID bookingId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        RosterRow row = new RosterRow(2, "", "", "", null, "", "", "", "", "");
        Booking booking = new Booking(bookingId, schoolId, "2026-2027");
        RosterImportBatch batch = new RosterImportBatch(booking, schoolId, UUID.randomUUID(), "roster.csv", "hash");
        when(parser.parse(any())).thenReturn(List.of(row));
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(batchService.createStartedBatch(any(), any(), any(), any(), any())).thenReturn(batch);
        when(rowValidator.validate(row)).thenCallRealMethod();
        when(batchService.complete(any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(invocation -> {
                    batch.complete(invocation.getArgument(1), invocation.getArgument(2), invocation.getArgument(3),
                            invocation.getArgument(4), invocation.getArgument(5), invocation.getArgument(6));
                    return batch;
                });

        RosterImportException exception = catchThrowableOfType(
                () -> service.importRoster(request(bookingId, schoolId)), RosterImportException.class);

        assertThat(exception.getResponse().status()).isEqualTo(RosterImportStatus.FAILED);
        assertThat(exception.getResponse().failedCount()).isEqualTo(1);
    }

    @Test
    void unauthorizedBookingCompletesAsRejectedAndAuditsDeniedAttempt() {
        UUID bookingId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        Booking booking = new Booking(bookingId, schoolId, "2026-2027");
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(authorizationService.canImportRosterForBooking(any(), any(), any())).thenReturn(false);

        RosterImportException exception = catchThrowableOfType(
                () -> service.importRoster(request(bookingId, schoolId)), RosterImportException.class);

        assertThat(exception.getResponse().status()).isEqualTo(RosterImportStatus.REJECTED);
        verify(auditService).recordDenied(any(), any());
    }

    @Test
    void parserFailureCompletesBatchAndAuditsFailure() {
        UUID bookingId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        Booking booking = new Booking(bookingId, schoolId, "2026-2027");
        RosterImportBatch batch = new RosterImportBatch(booking, schoolId, UUID.randomUUID(), "roster.csv", "hash");
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(batchService.createStartedBatch(any(), any(), any(), any(), any())).thenReturn(batch);
        when(parser.parse(any())).thenThrow(new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                "Roster template header is missing required columns", org.springframework.http.HttpStatus.BAD_REQUEST));
        when(batchService.complete(any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(invocation -> {
                    batch.complete(invocation.getArgument(1), invocation.getArgument(2), invocation.getArgument(3),
                            invocation.getArgument(4), invocation.getArgument(5), invocation.getArgument(6));
                    return batch;
                });

        RosterImportException exception = catchThrowableOfType(
                () -> service.importRoster(request(bookingId, schoolId)), RosterImportException.class);

        assertThat(exception.getResponse().status()).isEqualTo(RosterImportStatus.FAILED);
        verify(batchService).complete(any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), any());
        verify(auditService).record(any(), any());
    }

    private RosterImportRequest request(UUID bookingId, UUID schoolId) {
        MockMultipartFile file = new MockMultipartFile("file", "roster.csv", "text/csv",
                "fullName,parentPhone,dateOfBirth,className\nStudent,0901234567,2015-01-01,6A1\n"
                        .getBytes(StandardCharsets.UTF_8));
        return new RosterImportRequest(bookingId, UUID.randomUUID(), file);
    }

    private RosterRow row(String studentCode) {
        return new RosterRow(2, "Student", studentCode, "", LocalDate.of(2015, 1, 1),
                "", "", "0901234567", "6A1", "");
    }
}
