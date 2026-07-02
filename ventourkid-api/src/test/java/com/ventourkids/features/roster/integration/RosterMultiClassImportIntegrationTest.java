package com.ventourkids.features.roster.integration;

import com.ventourkids.features.roster.dto.RosterImportRequest;
import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.entity.SchoolClass;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.repository.BookingRepository;
import com.ventourkids.features.roster.service.BookingRosterService;
import com.ventourkids.features.roster.service.FileUploadSecurityValidator;
import com.ventourkids.features.roster.service.RosterAuditService;
import com.ventourkids.features.roster.service.RosterDuplicateDetector;
import com.ventourkids.features.roster.service.RosterFileParser;
import com.ventourkids.features.roster.service.RosterImportBatchService;
import com.ventourkids.features.roster.service.RosterImportService;
import com.ventourkids.features.roster.service.RosterRowValidator;
import com.ventourkids.features.roster.service.RosterAuthorizationService;
import com.ventourkids.features.roster.service.SchoolClassService;
import com.ventourkids.features.roster.service.StudentClassMembershipService;
import com.ventourkids.features.roster.service.StudentIdentityService;
import com.ventourkids.features.roster.service.StudentUpsertService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RosterMultiClassImportIntegrationTest {

    @Mock private RosterFileParser parser;
    @Mock private BookingRepository bookingRepository;
    @Mock private RosterImportBatchService batchService;
    @Mock private RosterRowValidator rowValidator;
    @Mock private RosterDuplicateDetector duplicateDetector;
    @Mock private SchoolClassService schoolClassService;
    @Mock private StudentUpsertService studentUpsertService;
    @Mock private StudentClassMembershipService membershipService;
    @Mock private BookingRosterService bookingRosterService;
    @Mock private RosterAuditService auditService;
    @Mock private RosterAuthorizationService authorizationService;

    private RosterImportService service;

    @BeforeEach
    void setUp() {
        service = new RosterImportService(
                new FileUploadSecurityValidator(),
                parser,
                new StudentIdentityService(),
                bookingRepository,
                batchService,
                rowValidator,
                duplicateDetector,
                schoolClassService,
                studentUpsertService,
                membershipService,
                bookingRosterService,
                auditService,
                authorizationService
        );
        when(authorizationService.canImportRosterForBooking(any(), any(), any())).thenReturn(true);
    }

    @Test
    void importMultiClass_AggregatesResultsProperly() {
        UUID bookingId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        String academicYear = "2026-2027";

        RosterRow row1 = new RosterRow(2, "Student 1", "S1", "", LocalDate.of(2015, 1, 1), "", "", "0911", "6A1", "");
        RosterRow row2 = new RosterRow(3, "Student 2", "S2", "", LocalDate.of(2015, 1, 1), "", "", "0922", "6A1", "");
        RosterRow row3 = new RosterRow(4, "Student 3", "S3", "", LocalDate.of(2015, 1, 1), "", "", "0933", "6A2", "");

        Booking booking = new Booking(bookingId, schoolId, academicYear);
        ReflectionTestUtils.setField(booking, "id", bookingId);

        RosterImportBatch batch = new RosterImportBatch(booking, schoolId, UUID.randomUUID(), "file.csv", "hash");
        ReflectionTestUtils.setField(batch, "id", UUID.randomUUID());

        SchoolClass class1 = new SchoolClass(schoolId, academicYear, "6A1", "6a1");
        ReflectionTestUtils.setField(class1, "id", UUID.randomUUID());
        
        SchoolClass class2 = new SchoolClass(schoolId, academicYear, "6A2", "6a2");
        ReflectionTestUtils.setField(class2, "id", UUID.randomUUID());

        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(batchService.createStartedBatch(any(), any(), any(), any(), any())).thenReturn(batch);
        when(parser.parse(any())).thenReturn(List.of(row1, row2, row3));

        // Mock class resolution: 6A1 existed (false), 6A2 is newly created (true)
        when(schoolClassService.findOrCreateClass(schoolId, academicYear, "6A1"))
                .thenReturn(new SchoolClassService.SchoolClassResult(class1, false));
        when(schoolClassService.findOrCreateClass(schoolId, academicYear, "6A2"))
                .thenReturn(new SchoolClassService.SchoolClassResult(class2, true));

        // Mock row validations
        when(rowValidator.validate(any())).thenReturn(List.of());
        when(duplicateDetector.duplicateInFile(any(), any(), any())).thenReturn(Optional.empty());
        when(duplicateDetector.duplicateInBooking(any(), any(), any())).thenReturn(Optional.empty());

        Student s1 = new Student(schoolId, "S1", "Student 1", null, null, null, "0911", "hash1");
        when(studentUpsertService.upsert(any(), eq(row1))).thenReturn(s1);
        Student s2 = new Student(schoolId, "S2", "Student 2", null, null, null, "0922", "hash2");
        when(studentUpsertService.upsert(any(), eq(row2))).thenReturn(s2);
        Student s3 = new Student(schoolId, "S3", "Student 3", null, null, null, "0933", "hash3");
        when(studentUpsertService.upsert(any(), eq(row3))).thenReturn(s3);

        when(membershipService.createOrReuse(any(), any(), any(), any(), any()))
                .thenReturn(StudentClassMembershipService.MembershipResult.success(null, true));

        when(batchService.complete(any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(i -> {
                    batch.complete(i.getArgument(1), i.getArgument(2), i.getArgument(3), i.getArgument(4), i.getArgument(5), i.getArgument(6));
                    return batch;
                });

        MockMultipartFile file = new MockMultipartFile("file", "roster.csv", "text/csv", "data".getBytes(StandardCharsets.UTF_8));
        RosterImportResponse response = service.importRoster(new RosterImportRequest(bookingId, UUID.randomUUID(), file));

        assertThat(response.status()).isEqualTo(RosterImportStatus.SUCCESS);
        assertThat(response.successCount()).isEqualTo(3);
        assertThat(response.createdClasses()).isEqualTo(1); // Only 6A2 was created
        assertThat(response.classSummary()).hasSize(2);
        
        assertThat(response.classSummary().get(0).className()).isEqualTo("6A1");
        assertThat(response.classSummary().get(0).studentCount()).isEqualTo(2);

        assertThat(response.classSummary().get(1).className()).isEqualTo("6A2");
        assertThat(response.classSummary().get(1).studentCount()).isEqualTo(1);
    }
}
