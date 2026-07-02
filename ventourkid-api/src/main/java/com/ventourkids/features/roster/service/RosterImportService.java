package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.ClassImportSummary;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterImportRequest;
import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.dto.RosterRowError;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.entity.SchoolClass;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.repository.BookingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Orchestrates roster import validation, duplicate detection, persistence, and audit emission.
 */
@Service
public class RosterImportService {
    private final FileUploadSecurityValidator fileUploadSecurityValidator;
    private final RosterFileParser rosterFileParser;
    private final StudentIdentityService identityService;
    private final BookingRepository bookingRepository;
    private final RosterImportBatchService batchService;
    private final RosterRowValidator rowValidator;
    private final RosterDuplicateDetector duplicateDetector;
    private final SchoolClassService schoolClassService;
    private final StudentUpsertService studentUpsertService;
    private final StudentClassMembershipService membershipService;
    private final BookingRosterService bookingRosterService;
    private final RosterAuditService auditService;
    private final RosterAuthorizationService authorizationService;

    /**
     * Creates a roster import service.
     *
     * @param fileUploadSecurityValidator upload security validator
     * @param rosterFileParser            file parser
     * @param identityService             identity hash service
     * @param bookingRepository           booking repository
     * @param batchService                batch service
     * @param rowValidator                row validator
     * @param duplicateDetector           duplicate detector
     * @param schoolClassService          class service
     * @param studentUpsertService        student upsert service
     * @param membershipService           membership service
     * @param bookingRosterService        booking roster service
     * @param auditService                audit service
     * @param authorizationService        booking ownership authorization service
     */
    public RosterImportService(FileUploadSecurityValidator fileUploadSecurityValidator,
                               RosterFileParser rosterFileParser,
                               StudentIdentityService identityService,
                               BookingRepository bookingRepository,
                               RosterImportBatchService batchService,
                               RosterRowValidator rowValidator,
                               RosterDuplicateDetector duplicateDetector,
                               SchoolClassService schoolClassService,
                               StudentUpsertService studentUpsertService,
                               StudentClassMembershipService membershipService,
                               BookingRosterService bookingRosterService,
                               RosterAuditService auditService,
                               RosterAuthorizationService authorizationService) {
        this.fileUploadSecurityValidator = fileUploadSecurityValidator;
        this.rosterFileParser = rosterFileParser;
        this.identityService = identityService;
        this.bookingRepository = bookingRepository;
        this.batchService = batchService;
        this.rowValidator = rowValidator;
        this.duplicateDetector = duplicateDetector;
        this.schoolClassService = schoolClassService;
        this.studentUpsertService = studentUpsertService;
        this.membershipService = membershipService;
        this.bookingRosterService = bookingRosterService;
        this.auditService = auditService;
        this.authorizationService = authorizationService;
    }

    /**
     * Imports a roster file into the booking roster.
     *
     * @param request import request
     * @return PII-safe import response
     */
    @Transactional(noRollbackFor = RosterImportException.class)
    public RosterImportResponse importRoster(RosterImportRequest request) {
        fileUploadSecurityValidator.validate(request.file());
        Booking booking = bookingRepository.findById(request.bookingId())
                .orElseThrow(() -> new AppException(RosterErrorCode.ROSTER_UNAUTHORIZED_BOOKING_ACCESS.name(),
                        "Booking is not available for roster import", HttpStatus.FORBIDDEN));
        if (!authorizationService.canImportRosterForBooking(request.uploadedByUserId(), request.authorities(), booking)) {
            auditService.recordDenied(booking, request.uploadedByUserId());
            RosterImportResponse response = new RosterImportResponse(null, RosterImportStatus.REJECTED,
                    0, 0, 0, 0, List.of(), List.of(new RosterRowError(
                    0, "bookingId", RosterErrorCode.ROSTER_UNAUTHORIZED_BOOKING_ACCESS,
                    "Booking is not available for roster import")));
            throw new RosterImportException("Booking is not available for roster import", HttpStatus.FORBIDDEN, response);
        }
        UUID schoolId = booking.getSchoolId();
        String academicYear = booking.getAcademicYear();
        byte[] fileBytes = readFileBytes(request);
        String fileHash = identityService.fileHash(fileBytes);
        RosterImportBatch batch = batchService.createStartedBatch(
                booking,
                schoolId,
                request.uploadedByUserId(),
                fileUploadSecurityValidator.safeFilename(request.file().getOriginalFilename()),
                fileHash);

        List<RosterRow> rows;
        try {
            rows = rosterFileParser.parse(request.file());
        } catch (AppException exception) {
            RosterImportBatch completed = batchService.complete(batch, RosterImportStatus.FAILED,
                    0, 0, 0, 0, exception.getCode());
            RosterImportResponse response = new RosterImportResponse(completed.getId(), RosterImportStatus.FAILED,
                    0, 0, 0, 0, List.of(), List.of(new RosterRowError(
                    0, "file", rosterErrorCode(exception), exception.getMessage())));
            auditService.record(completed, response);
            throw new RosterImportException(exception.getMessage(), exception.getStatus(), response);
        }
        List<RosterRowError> errors = new ArrayList<>();
        Set<Integer> failedRowNumbers = new HashSet<>();
        Set<String> seenKeys = new HashSet<>();
        Map<String, ClassImportSummary> classSummary = new LinkedHashMap<>();
        Map<String, Boolean> createdClassKeys = new HashMap<>();
        List<BookingRosterService.BookingRosterLink> rosterLinks = new ArrayList<>();
        int successRows = 0;

        for (RosterRow row : rows) {
            List<RosterRowError> rowErrors = new ArrayList<>(rowValidator.validate(row));
            if (rowErrors.isEmpty()) {
                duplicateDetector.duplicateInFile(schoolId, row, seenKeys).ifPresent(rowErrors::add);
            }
            if (rowErrors.isEmpty()) {
                duplicateDetector.duplicateInBooking(booking.getId(), schoolId, row).ifPresent(rowErrors::add);
            }
            if (!rowErrors.isEmpty()) {
                errors.addAll(rowErrors);
                failedRowNumbers.add(row.rowNumber());
                continue;
            }

            SchoolClassService.SchoolClassResult classResult = schoolClassService.findOrCreateClass(
                    schoolId, academicYear, row.className());
            SchoolClass schoolClass = classResult.schoolClass();
            Student student = studentUpsertService.upsert(schoolId, row);
            StudentClassMembershipService.MembershipResult membershipResult = membershipService.createOrReuse(
                    schoolId, academicYear, student, schoolClass, row);
            if (membershipResult.hasError()) {
                errors.add(membershipResult.error());
                failedRowNumbers.add(row.rowNumber());
                continue;
            }
            rosterLinks.add(new BookingRosterService.BookingRosterLink(
                    booking, student, schoolClass, batch, row.rowNumber(), row.notes()));
            if (membershipResult.createdMembership()) {
                schoolClass.incrementStudentCount();
                schoolClassService.save(schoolClass);
            }
            createdClassKeys.putIfAbsent(schoolClass.getNormalizedClassName(), classResult.createdClass());
            classSummary.compute(schoolClass.getNormalizedClassName(), (key, existing) -> {
                if (existing == null) {
                    return new ClassImportSummary(schoolClass.getId(), schoolClass.getClassName(),
                            schoolClass.getNormalizedClassName(), 1, classResult.createdClass());
                }
                return existing.incrementStudentCount();
            });
            successRows++;
        }

        bookingRosterService.createLinks(rosterLinks);
        int failedRows = failedRowNumbers.size();
        RosterImportStatus status = resolveStatus(rows.size(), successRows);
        String failureCode = status == RosterImportStatus.FAILED ? RosterErrorCode.ROSTER_ALL_ROWS_INVALID.name() : null;
        RosterImportBatch completed = batchService.complete(batch, status, rows.size(), successRows, failedRows,
                (int) createdClassKeys.values().stream().filter(Boolean::booleanValue).count(), failureCode);
        RosterImportResponse response = new RosterImportResponse(
                completed.getId(),
                status,
                rows.size(),
                successRows,
                failedRows,
                (int) createdClassKeys.values().stream().filter(Boolean::booleanValue).count(),
                List.copyOf(classSummary.values()),
                List.copyOf(errors));
        auditService.record(completed, response);
        if (status == RosterImportStatus.FAILED) {
            throw new RosterImportException("All roster rows are invalid", HttpStatus.BAD_REQUEST, response);
        }
        return response;
    }

    private RosterErrorCode rosterErrorCode(AppException exception) {
        try {
            return RosterErrorCode.valueOf(exception.getCode());
        } catch (IllegalArgumentException ignored) {
            return RosterErrorCode.ROSTER_TEMPLATE_MISMATCH;
        }
    }

    private byte[] readFileBytes(RosterImportRequest request) {
        try {
            return request.file().getBytes();
        } catch (Exception exception) {
            throw new AppException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(),
                    "Roster file could not be read", HttpStatus.BAD_REQUEST);
        }
    }

    private RosterImportStatus resolveStatus(int totalRows, int successRows) {
        if (successRows == 0) {
            return RosterImportStatus.FAILED;
        }
        if (successRows == totalRows) {
            return RosterImportStatus.SUCCESS;
        }
        return RosterImportStatus.PARTIAL_SUCCESS;
    }
}
