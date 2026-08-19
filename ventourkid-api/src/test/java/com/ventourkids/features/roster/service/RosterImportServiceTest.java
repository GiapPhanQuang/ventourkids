package com.ventourkids.features.roster.service;

import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.roster.config.RosterRetentionProperties;
import com.ventourkids.features.roster.dto.ParsedRosterWorkbook;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterImportRequest;
import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.dto.RosterReImportMode;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.dto.RosterRowError;
import com.ventourkids.features.roster.dto.AccompanyingRow;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RosterImportServiceTest {
    private final FileUploadSecurityValidator fileValidator = mock(FileUploadSecurityValidator.class);
    private final RosterFileParser parser = mock(RosterFileParser.class);
    private final StudentIdentityService identityService = new StudentIdentityService();
    private final BookingRepository bookingRepository = mock(BookingRepository.class);
    private final RosterImportBatchService batchService = mock(RosterImportBatchService.class);
    private final RosterRowValidator rowValidator = mock(RosterRowValidator.class);
    private final AccompanyingRowValidator accompanyingRowValidator = mock(AccompanyingRowValidator.class);
    private final AccompanyingDuplicateDetector accompanyingDuplicateDetector = mock(AccompanyingDuplicateDetector.class);
    private final BookingRosterService bookingRosterService = mock(BookingRosterService.class);
    private final BookingRosterAccompanyingService accompanyingService = mock(BookingRosterAccompanyingService.class);
    private final RosterAuditService auditService = mock(RosterAuditService.class);
    private final RosterAuthorizationService authorizationService = mock(RosterAuthorizationService.class);
    private final BookingVersionRepository bookingVersionRepository = mock(BookingVersionRepository.class);
    private final OperationPlanRepository operationPlanRepository = mock(OperationPlanRepository.class);
    private final OperationPlanService operationPlanService = mock(OperationPlanService.class);
    private final RosterRetentionProperties retentionProperties = new RosterRetentionProperties();
    private final RosterStudentMedicalService medicalService = mock(RosterStudentMedicalService.class);
    private final RosterVehicleAssignmentService vehicleAssignmentService = mock(RosterVehicleAssignmentService.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);

    private RosterImportService service;
    private Booking booking;
    private OperationPlan operationPlan;
    private UUID schoolId;
    private RosterImportBatch batch;

    @BeforeEach
    void setUp() {
        schoolId = UUID.randomUUID();
        booking = new Booking(UUID.randomUUID(), schoolId, "2026-2027");
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setDesiredTourDate(LocalDate.of(2026, 7, 20));
        operationPlan = new OperationPlan();
        operationPlan.setId(UUID.randomUUID());
        operationPlan.setBookingId(booking.getId());
        operationPlan.setBookingVersionId(UUID.randomUUID());
        batch = new RosterImportBatch(booking, schoolId, UUID.randomUUID(), "file.csv", "hash",
                Instant.now().plusSeconds(86400));
        service = new RosterImportService(fileValidator, parser, identityService, bookingRepository, batchService,
                rowValidator, accompanyingRowValidator, accompanyingDuplicateDetector,
                new ClassNameNormalizer(), bookingRosterService, accompanyingService, auditService,
                authorizationService, retentionProperties, transactionManager,
                bookingVersionRepository, operationPlanRepository, operationPlanService,
                medicalService, vehicleAssignmentService);
        when(bookingRosterService.createRows(any())).thenReturn(List.of(UUID.randomUUID(), UUID.randomUUID()));
        when(accompanyingService.createRows(any())).thenReturn(List.of());
        when(vehicleAssignmentService.applyFromImport(any(), any(), any(), any(), any()))
                .thenReturn(new RosterVehicleAssignmentService.AssignmentResult(0, 0, List.of()));
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        when(operationPlanRepository.findByBookingId(booking.getId())).thenReturn(Optional.of(operationPlan));
        when(operationPlanRepository.findById(operationPlan.getId())).thenReturn(Optional.of(operationPlan));
        when(authorizationService.canImportRosterForBooking(any(), any(), eq(booking))).thenReturn(true);
        when(fileValidator.safeFilename(any())).thenReturn("file.csv");
        when(batchService.createStartedBatch(eq(booking), eq(schoolId), any(), eq("file.csv"), any(), any()))
                .thenReturn(batch);
        when(batchService.findById(batch.getId())).thenReturn(batch);
        when(accompanyingDuplicateDetector.duplicateInFile(any(), any(), any())).thenReturn(Optional.empty());
        when(accompanyingDuplicateDetector.loadExistingActive(operationPlan.getId()))
                .thenReturn(AccompanyingDuplicateDetector.ExistingAccompanyingIndex.empty());
        when(batchService.complete(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(invocation -> {
                    RosterImportBatch target = invocation.getArgument(0);
                    target.complete(invocation.getArgument(1), invocation.getArgument(2), invocation.getArgument(3),
                            invocation.getArgument(4), invocation.getArgument(5));
                    return target;
                });
    }

    @Test
    void importsValidRowsIntoOperationPlanScopedRoster() {
        when(parser.parseWorkbookContent(any(), any())).thenReturn(new ParsedRosterWorkbook(
                List.of(row(2, "S001", "6A1"), row(3, "S002", "6A1")), List.of()));
        when(rowValidator.validate(any())).thenReturn(List.of());

        RosterImportResponse response = service.importRoster(request());

        String expectedPhoneHash = identityService.parentPhoneHash(schoolId, "0901234567");
        assertThat(response.status()).isEqualTo(RosterImportStatus.SUCCESS);
        assertThat(response.successCount()).isEqualTo(2);
        assertThat(response.classSummary()).hasSize(1);
        assertThat(response.classSummary().get(0).studentCount()).isEqualTo(2);
        verify(bookingRosterService).createRows(org.mockito.ArgumentMatchers.argThat(rows ->
                rows.size() == 2 && rows.stream().allMatch(row ->
                        operationPlan.getId().equals(row.operationPlan().getId())
                                && expectedPhoneHash.equals(row.parentPhoneHash()))));
        verify(auditService).record(eq(batch), any());
    }

    @Test
    void returnsPartialSuccessWhenSomeRowsFailValidation() {
        RosterRow valid = row(2, "S001", "6A1");
        RosterRow invalid = row(3, "", "");
        when(parser.parseWorkbookContent(any(), any())).thenReturn(new ParsedRosterWorkbook(List.of(valid, invalid), List.of()));
        when(rowValidator.validate(valid)).thenReturn(List.of());
        when(rowValidator.validate(invalid)).thenReturn(List.of(new RosterRowError(
                3, "className", RosterErrorCode.ROSTER_CLASS_NAME_REQUIRED, "Class name is required")));

        RosterImportResponse response = service.importRoster(request());

        assertThat(response.status()).isEqualTo(RosterImportStatus.PARTIAL_SUCCESS);
        assertThat(response.successCount()).isEqualTo(1);
        assertThat(response.failedCount()).isEqualTo(1);
        verify(bookingRosterService).createRows(org.mockito.ArgumentMatchers.argThat(rows ->
                rows.size() == 1 && operationPlan.getId().equals(rows.get(0).operationPlan().getId())));
    }

    @Test
    void throwsWhenAllRowsInvalid() {
        RosterRow invalid = row(2, "", "");
        when(parser.parseWorkbookContent(any(), any())).thenReturn(new ParsedRosterWorkbook(List.of(invalid), List.of()));
        when(rowValidator.validate(invalid)).thenReturn(List.of(new RosterRowError(
                2, "className", RosterErrorCode.ROSTER_CLASS_NAME_REQUIRED, "Class name is required")));

        assertThatThrownBy(() -> service.importRoster(request()))
                .isInstanceOf(RosterImportException.class)
                .hasMessageContaining("Tất cả các dòng dữ liệu đều không hợp lệ");
        verify(bookingRosterService).createRows(List.of());
    }

    @Test
    void rejectsWholeImportWhenAcceptedContractCountIsExceeded() {
        BookingVersion accepted = acceptedVersion(0, 0, 0);
        when(bookingVersionRepository.findByBooking_IdAndStatus(booking.getId(),
                com.ventourkids.features.booking.entity.BookingVersionStatus.ACCEPTED))
                .thenReturn(Optional.of(accepted));
        when(parser.parseWorkbookContent(any(), any())).thenReturn(new ParsedRosterWorkbook(
                List.of(row(2, "S001", "6A1")), List.of(new AccompanyingRow(3, "Adults", "Teacher",
                AccompanyingParticipantRole.HOMEROOM_TEACHER, "0901234568", "6A1"),
                new AccompanyingRow(4, "Adults", "Parent", AccompanyingParticipantRole.ACCOMPANYING_PARENT,
                        "0901234569", "6A1"))));

        assertThatThrownBy(() -> service.importRoster(request()))
                .isInstanceOfSatisfying(RosterImportException.class, exception -> {
                    assertThat(exception.getResponse().status()).isEqualTo(RosterImportStatus.FAILED);
                    assertThat(exception.getResponse().errors()).extracting(RosterRowError::code).contains(
                            RosterErrorCode.ROSTER_CONTRACT_STUDENT_COUNT_MISMATCH,
                            RosterErrorCode.ROSTER_CONTRACT_TEACHER_COUNT_MISMATCH,
                            RosterErrorCode.ROSTER_CONTRACT_PARENT_COUNT_MISMATCH);
                });
        verify(bookingRosterService, never()).createRows(any());
        verify(accompanyingService, never()).createRows(any());
    }

    @Test
    void acceptsHomeroomTeacherAndAccompanyingParentInContractCounts() {
        BookingVersion accepted = acceptedVersion(1, 1, 1);
        when(bookingVersionRepository.findByBooking_IdAndStatus(booking.getId(),
                com.ventourkids.features.booking.entity.BookingVersionStatus.ACCEPTED))
                .thenReturn(Optional.of(accepted));
        when(parser.parseWorkbookContent(any(), any())).thenReturn(new ParsedRosterWorkbook(
                List.of(row(2, "S001", "6A1")), List.of(
                new AccompanyingRow(3, "Adults", "Teacher", AccompanyingParticipantRole.HOMEROOM_TEACHER,
                        "0901234568", "6A1"),
                new AccompanyingRow(4, "Adults", "Parent", AccompanyingParticipantRole.ACCOMPANYING_PARENT,
                        "0901234569", "6A1"))));
        when(rowValidator.validate(any())).thenReturn(List.of());
        when(accompanyingRowValidator.validate(any())).thenReturn(List.of());
        when(accompanyingService.createRows(any())).thenReturn(List.of(UUID.randomUUID(), UUID.randomUUID()));

        assertThat(service.importRoster(request()).status()).isEqualTo(RosterImportStatus.SUCCESS);
        verify(bookingRosterService).createRows(any());
        verify(accompanyingService).createRows(any());
    }

    @Test
    void acceptsImportWhenCountsAreBelowAcceptedContract() {
        BookingVersion accepted = acceptedVersion(2, 2, 2);
        when(bookingVersionRepository.findByBooking_IdAndStatus(booking.getId(),
                com.ventourkids.features.booking.entity.BookingVersionStatus.ACCEPTED))
                .thenReturn(Optional.of(accepted));
        when(parser.parseWorkbookContent(any(), any())).thenReturn(new ParsedRosterWorkbook(
                List.of(row(2, "S001", "6A1")), List.of()));
        when(rowValidator.validate(any())).thenReturn(List.of());

        assertThat(service.importRoster(request()).status()).isEqualTo(RosterImportStatus.SUCCESS);
        verify(bookingRosterService).createRows(any());
    }

    @Test
    void rejectsWholeImportWhenStudentClassIsOutsideBookedGrade() {
        booking.setTargetGrade("Khối 6");
        BookingVersion accepted = acceptedVersion(1, 0, 0);
        when(bookingVersionRepository.findByBooking_IdAndStatus(booking.getId(),
                com.ventourkids.features.booking.entity.BookingVersionStatus.ACCEPTED))
                .thenReturn(Optional.of(accepted));
        when(parser.parseWorkbookContent(any(), any())).thenReturn(new ParsedRosterWorkbook(
                List.of(row(2, "S001", "7A1")), List.of()));

        assertThatThrownBy(() -> service.importRoster(request()))
                .isInstanceOfSatisfying(RosterImportException.class, exception ->
                        assertThat(exception.getResponse().errors()).extracting(RosterRowError::code)
                                .contains(RosterErrorCode.ROSTER_CONTRACT_GRADE_MISMATCH));
        verify(bookingRosterService, never()).createRows(any());
    }

    @Test
    void rejectsImportWhenBookingIsNotConfirmed() {
        booking.setStatus(BookingStatus.ACCEPTED);

        assertThatThrownBy(() -> service.importRoster(request()))
                .isInstanceOfSatisfying(RosterImportException.class, exception -> {
                    assertThat(exception.getStatus()).isEqualTo(org.springframework.http.HttpStatus.FORBIDDEN);
                    assertThat(exception.getResponse().errors()).singleElement()
                            .satisfies(error -> assertThat(error.code())
                                    .isEqualTo(RosterErrorCode.ROSTER_BOOKING_NOT_CONFIRMED));
                });

        verify(batchService, never()).createStartedBatch(any(), any(), any(), any(), any(), any());
        verify(bookingRosterService, never()).createRows(any());
        verify(operationPlanService, never()).ensureForConfirmedBooking(any(), any());
    }

    @Test
    void rejectsImportWhenRosterIsLocked() {
        operationPlan.setRosterLockedAt(Instant.now());

        assertThatThrownBy(() -> service.importRoster(request()))
                .isInstanceOfSatisfying(RosterImportException.class, exception -> {
                    assertThat(exception.getStatus()).isEqualTo(org.springframework.http.HttpStatus.FORBIDDEN);
                    assertThat(exception.getResponse().errors()).singleElement()
                            .satisfies(error -> assertThat(error.code())
                                    .isEqualTo(RosterErrorCode.ROSTER_LOCKED));
                });

        verify(batchService, never()).createStartedBatch(any(), any(), any(), any(), any(), any());
        verify(bookingRosterService, never()).createRows(any());
    }

    private RosterImportRequest request() {
        return new RosterImportRequest(booking.getId(), UUID.randomUUID(), Set.of("ROLE_ADMIN"),
                new MockMultipartFile("file", "file.csv", "text/csv",
                        """
                                fullName,parentPhone,dateOfBirth,className,identityNumber,studentCode,gender
                                Student,0901234567,2015-01-01,6A1,,S001,Nam
                                """.getBytes()));
    }

    private RosterRow row(int rowNumber, String studentCode, String className) {
        return new RosterRow(rowNumber, "Student " + rowNumber, studentCode, "", LocalDate.of(2015, 1, 1),
                "Nam", "Parent", "0901234567", className, "");
    }

    private BookingVersion acceptedVersion(int students, int teachers, int parents) {
        BookingVersion version = new BookingVersion();
        version.setNumberOfStudents(students);
        version.setNumberOfTeachers(teachers);
        version.setNumberOfParents(parents);
        return version;
    }
}
