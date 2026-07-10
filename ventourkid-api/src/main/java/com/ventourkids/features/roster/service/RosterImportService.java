package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.roster.config.RosterRetentionProperties;
import com.ventourkids.features.roster.dto.ClassImportSummary;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterImportRequest;
import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.dto.RosterRowError;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Orchestrates booking-scoped roster import validation, duplicate detection, persistence, and audit emission.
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
    private final ClassNameNormalizer classNameNormalizer;
    private final BookingRosterService bookingRosterService;
    private final RosterAuditService auditService;
    private final RosterAuthorizationService authorizationService;
    private final RosterRetentionProperties retentionProperties;

    public RosterImportService(FileUploadSecurityValidator fileUploadSecurityValidator,
                               RosterFileParser rosterFileParser,
                               StudentIdentityService identityService,
                               BookingRepository bookingRepository,
                               RosterImportBatchService batchService,
                               RosterRowValidator rowValidator,
                               RosterDuplicateDetector duplicateDetector,
                               ClassNameNormalizer classNameNormalizer,
                               BookingRosterService bookingRosterService,
                               RosterAuditService auditService,
                               RosterAuthorizationService authorizationService,
                               RosterRetentionProperties retentionProperties) {
        this.fileUploadSecurityValidator = fileUploadSecurityValidator;
        this.rosterFileParser = rosterFileParser;
        this.identityService = identityService;
        this.bookingRepository = bookingRepository;
        this.batchService = batchService;
        this.rowValidator = rowValidator;
        this.duplicateDetector = duplicateDetector;
        this.classNameNormalizer = classNameNormalizer;
        this.bookingRosterService = bookingRosterService;
        this.auditService = auditService;
        this.authorizationService = authorizationService;
        this.retentionProperties = retentionProperties;
    }

    @Transactional(noRollbackFor = RosterImportException.class)
    public RosterImportResponse importRoster(RosterImportRequest request) {
        fileUploadSecurityValidator.validate(request.file());
        Booking booking = bookingRepository.findById(request.bookingId())
                .orElseThrow(() -> new AppException(RosterErrorCode.ROSTER_UNAUTHORIZED_BOOKING_ACCESS.name(),
                        "Booking is not available for roster import", HttpStatus.FORBIDDEN));
        if (!authorizationService.canImportRosterForBooking(request.uploadedByUserId(), request.authorities(), booking)) {
            auditService.recordDenied(booking, request.uploadedByUserId());
            RosterImportResponse response = new RosterImportResponse(null, RosterImportStatus.REJECTED,
                    0, 0, 0, List.of(), List.of(new RosterRowError(
                    0, "bookingId", RosterErrorCode.ROSTER_UNAUTHORIZED_BOOKING_ACCESS,
                    "Booking is not available for roster import")));
            throw new RosterImportException("Booking is not available for roster import", HttpStatus.FORBIDDEN, response);
        }

        UUID schoolId = booking.getSchoolId();
        Instant retentionExpiresAt = retentionDeadline(booking);
        byte[] fileBytes = readFileBytes(request);
        String fileHash = identityService.fileHash(fileBytes);
        RosterImportBatch batch = batchService.createStartedBatch(
                booking,
                schoolId,
                request.uploadedByUserId(),
                fileUploadSecurityValidator.safeFilename(request.file().getOriginalFilename()),
                fileHash,
                retentionExpiresAt);

        List<RosterRow> rows = parseRows(request, batch);
        List<RosterRowError> errors = new ArrayList<>();
        Set<Integer> failedRowNumbers = new HashSet<>();
        Set<String> seenKeys = new HashSet<>();
        Map<String, ClassImportSummary> classSummary = new LinkedHashMap<>();
        List<BookingRosterService.BookingRosterRow> rosterRows = new ArrayList<>();

        for (RosterRow row : rows) {
            List<RosterRowError> rowErrors = new ArrayList<>(rowValidator.validate(row));
            if (rowErrors.isEmpty()) {
                duplicateDetector.duplicateInFile(booking.getId(), schoolId, row, seenKeys).ifPresent(rowErrors::add);
            }
            if (rowErrors.isEmpty()) {
                duplicateDetector.duplicateInBooking(booking.getId(), schoolId, row).ifPresent(rowErrors::add);
            }
            if (!rowErrors.isEmpty()) {
                errors.addAll(rowErrors);
                failedRowNumbers.add(row.rowNumber());
                continue;
            }

            String normalizedClassName = classNameNormalizer.normalize(row.className());
            String studentCodeHash = identityService.studentCodeHash(schoolId, row);
            String rosterIdentityHash = identityService.rosterIdentityHash(booking.getId(), schoolId, row);
            rosterRows.add(new BookingRosterService.BookingRosterRow(
                    booking, schoolId, batch, row, normalizedClassName, studentCodeHash, rosterIdentityHash,
                    retentionExpiresAt));
            classSummary.compute(normalizedClassName, (key, existing) -> existing == null
                    ? new ClassImportSummary(row.className().trim(), normalizedClassName, 1)
                    : existing.incrementStudentCount());
        }

        bookingRosterService.createRows(rosterRows);
        int successRows = rosterRows.size();
        int failedRows = failedRowNumbers.size();
        RosterImportStatus status = resolveStatus(rows.size(), successRows);
        String failureCode = status == RosterImportStatus.FAILED ? RosterErrorCode.ROSTER_ALL_ROWS_INVALID.name() : null;
        RosterImportBatch completed = batchService.complete(batch, status, rows.size(), successRows, failedRows,
                failureCode);
        RosterImportResponse response = new RosterImportResponse(
                completed.getId(),
                status,
                rows.size(),
                successRows,
                failedRows,
                List.copyOf(classSummary.values()),
                List.copyOf(errors));
        auditService.record(completed, response);
        if (status == RosterImportStatus.FAILED) {
            throw new RosterImportException("All roster rows are invalid", HttpStatus.BAD_REQUEST, response);
        }
        return response;
    }

    private List<RosterRow> parseRows(RosterImportRequest request, RosterImportBatch batch) {
        try {
            return rosterFileParser.parse(request.file());
        } catch (AppException exception) {
            RosterImportBatch completed = batchService.complete(batch, RosterImportStatus.FAILED,
                    0, 0, 0, exception.getCode());
            RosterImportResponse response = new RosterImportResponse(completed.getId(), RosterImportStatus.FAILED,
                    0, 0, 0, List.of(), List.of(new RosterRowError(
                    0, "file", rosterErrorCode(exception), exception.getMessage())));
            auditService.record(completed, response);
            throw new RosterImportException(exception.getMessage(), exception.getStatus(), response);
        }
    }

    private Instant retentionDeadline(Booking booking) {
        if (booking.getDesiredTourDate() == null) {
            return Instant.now().plusSeconds(retentionProperties.getDays() * 24L * 60L * 60L);
        }
        return booking.getDesiredTourDate()
                .plusDays(retentionProperties.getDays())
                .atStartOfDay()
                .toInstant(ZoneOffset.UTC);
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
