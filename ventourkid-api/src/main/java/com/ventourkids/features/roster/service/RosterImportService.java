package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.roster.config.RosterRetentionProperties;
import com.ventourkids.features.roster.dto.AccompanyingRow;
import com.ventourkids.features.roster.dto.ClassImportSummary;
import com.ventourkids.features.roster.dto.ParsedRosterWorkbook;
import com.ventourkids.features.roster.dto.RoleImportSummary;
import com.ventourkids.features.roster.dto.RosterReImportMode;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterImportRequest;
import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.dto.RosterImportScope;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.dto.RosterRowError;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.event.OperationPlanEvents;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import jakarta.annotation.PreDestroy;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Orchestrates booking-scoped roster import validation, persistence, and audit emission.
 */
@Service
public class RosterImportService {
    private static final Logger LOGGER = LoggerFactory.getLogger(RosterImportService.class);

    private final FileUploadSecurityValidator fileUploadSecurityValidator;
    private final RosterFileParser rosterFileParser;
    private final StudentIdentityService identityService;
    private final BookingRepository bookingRepository;
    private final RosterImportBatchService batchService;
    private final RosterRowValidator rowValidator;
    private final AccompanyingRowValidator accompanyingRowValidator;
    private final AccompanyingDuplicateDetector accompanyingDuplicateDetector;
    private final ClassNameNormalizer classNameNormalizer;
    private final BookingRosterService bookingRosterService;
    private final BookingRosterAccompanyingService accompanyingService;
    private final RosterAuditService auditService;
    private final RosterAuthorizationService authorizationService;
    private final RosterRetentionProperties retentionProperties;
    private final TransactionTemplate transactionTemplate;
    private final BookingVersionRepository bookingVersionRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final OperationPlanService operationPlanService;
    private final RosterStudentMedicalService medicalService;
    private final RosterVehicleAssignmentService vehicleAssignmentService;
    private final ApplicationEventPublisher eventPublisher;
    private final ExecutorService asyncImportExecutor = Executors.newFixedThreadPool(2);
    private final Map<UUID, RosterImportResponse> asyncResults = new ConcurrentHashMap<>();

    public RosterImportService(FileUploadSecurityValidator fileUploadSecurityValidator,
                               RosterFileParser rosterFileParser,
                               StudentIdentityService identityService,
                               BookingRepository bookingRepository,
                               RosterImportBatchService batchService,
                               RosterRowValidator rowValidator,
                               AccompanyingRowValidator accompanyingRowValidator,
                               AccompanyingDuplicateDetector accompanyingDuplicateDetector,
                               ClassNameNormalizer classNameNormalizer,
                               BookingRosterService bookingRosterService,
                               BookingRosterAccompanyingService accompanyingService,
                               RosterAuditService auditService,
                               RosterAuthorizationService authorizationService,
                               RosterRetentionProperties retentionProperties,
                               org.springframework.transaction.PlatformTransactionManager transactionManager,
                               BookingVersionRepository bookingVersionRepository,
                               OperationPlanRepository operationPlanRepository,
                               OperationPlanService operationPlanService,
                               RosterStudentMedicalService medicalService,
                               RosterVehicleAssignmentService vehicleAssignmentService,
                               ApplicationEventPublisher eventPublisher) {
        this.fileUploadSecurityValidator = fileUploadSecurityValidator;
        this.rosterFileParser = rosterFileParser;
        this.identityService = identityService;
        this.bookingRepository = bookingRepository;
        this.batchService = batchService;
        this.rowValidator = rowValidator;
        this.accompanyingRowValidator = accompanyingRowValidator;
        this.accompanyingDuplicateDetector = accompanyingDuplicateDetector;
        this.classNameNormalizer = classNameNormalizer;
        this.bookingRosterService = bookingRosterService;
        this.accompanyingService = accompanyingService;
        this.auditService = auditService;
        this.authorizationService = authorizationService;
        this.retentionProperties = retentionProperties;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.bookingVersionRepository = bookingVersionRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.operationPlanService = operationPlanService;
        this.medicalService = medicalService;
        this.vehicleAssignmentService = vehicleAssignmentService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(noRollbackFor = RosterImportException.class)
    public RosterImportResponse importRoster(RosterImportRequest request) {
        RosterImportWork work = startImport(request);
        return processStartedImport(work);
    }

    public RosterImportResponse startAsyncImport(RosterImportRequest request) {
        RosterImportWork work = startImport(request);
        RosterImportResponse started = new RosterImportResponse(work.batch().getId(), RosterImportStatus.STARTED,
                0, 0, 0, 0, 0, 0, List.of(), List.of());
        asyncResults.put(work.batch().getId(), started);
        asyncImportExecutor.submit(() -> runAsyncImport(work));
        return started;
    }

    public RosterImportResponse getImportStatus(UUID bookingId, UUID batchId) {
        RosterImportBatch batch = batchService.findById(batchId);
        if (!batch.getBookingId().equals(bookingId)) {
            throw new AppException(RosterErrorCode.ROSTER_UNAUTHORIZED_BOOKING_ACCESS.name(),
                    "Bạn không có quyền thao tác trên booking này", HttpStatus.FORBIDDEN);
        }
        RosterImportResponse cached = asyncResults.get(batchId);
        if (cached != null && cached.status() == RosterImportStatus.STARTED) {
            if (batch.getStatus() != RosterImportStatus.STARTED) {
                cached = toBatchResponse(batch);
                asyncResults.put(batchId, cached);
            }
            return cached;
        }
        if (cached != null) {
            return cached;
        }
        return toBatchResponse(batch);
    }

    @PreDestroy
    public void shutdownAsyncImportExecutor() {
        asyncImportExecutor.shutdown();
    }

    private RosterImportWork startImport(RosterImportRequest request) {
        fileUploadSecurityValidator.validate(request.file());
        Booking booking = bookingRepository.findById(request.bookingId())
                .orElseThrow(() -> new AppException(RosterErrorCode.ROSTER_UNAUTHORIZED_BOOKING_ACCESS.name(),
                        "Booking is not available for roster import", HttpStatus.FORBIDDEN));
        if (!authorizationService.canImportRosterForBooking(request.uploadedByUserId(), request.authorities(), booking)) {
            auditService.recordDenied(booking, request.uploadedByUserId());
            RosterImportResponse response = new RosterImportResponse(null, RosterImportStatus.REJECTED,
                    0, 0, 0, List.of(), List.of(new RosterRowError(
                    0, "bookingId", RosterErrorCode.ROSTER_UNAUTHORIZED_BOOKING_ACCESS,
                    "Bạn không có quyền import danh sách cho booking này")));
            throw new RosterImportException("Booking chưa sẵn sàng để nhận danh sách", HttpStatus.FORBIDDEN, response);
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            auditService.recordDenied(booking, request.uploadedByUserId());
            RosterImportResponse response = new RosterImportResponse(null, RosterImportStatus.REJECTED,
                    0, 0, 0, List.of(), List.of(new RosterRowError(
                    0, "bookingId", RosterErrorCode.ROSTER_BOOKING_NOT_CONFIRMED,
                    "Chỉ được phép import danh sách sau khi booking đã được xác nhận")));
            throw new RosterImportException("Chỉ cho phép import danh sách sau khi booking đã được xác nhận",
                    HttpStatus.FORBIDDEN, response);
        }

        OperationPlan operationPlan = ensureOperationPlan(booking);
        if (operationPlan.getRosterLockedAt() != null) {
            auditService.recordDenied(booking, request.uploadedByUserId());
            RosterImportResponse response = new RosterImportResponse(null, RosterImportStatus.REJECTED,
                    0, 0, 0, List.of(), List.of(new RosterRowError(
                    0, "bookingId", RosterErrorCode.ROSTER_LOCKED,
                    "Danh sách đã chốt và không thể import lại")));
            throw new RosterImportException("Danh sách đã chốt và không thể import lại",
                    HttpStatus.FORBIDDEN, response);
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
        LOGGER.info("Roster import accepted batchId={} bookingId={} operationPlanId={} scope={} mode={} fileSizeBytes={}",
                batch.getId(), booking.getId(), operationPlan.getId(), request.importScope(), request.reImportMode(),
                fileBytes.length);

        return new RosterImportWork(
                request.bookingId(),
                request.uploadedByUserId(),
                request.authorities(),
                request.file().getOriginalFilename(),
                request.file().getContentType(),
                request.reImportMode(),
                request.importScope(),
                operationPlan.getId(),
                booking,
                schoolId,
                retentionExpiresAt,
                fileBytes,
                batch);
    }

    private void runAsyncImport(RosterImportWork work) {
        try {
            RosterImportResponse response = transactionTemplate.execute(status -> {
                try {
                    return processStartedImport(work);
                } catch (RosterImportException exception) {
                    return exception.getResponse();
                }
            });
            if (response != null) {
                asyncResults.put(work.batch().getId(), response);
            }
        } catch (Exception exception) {
            LOGGER.error("Async roster import failed batchId={}", work.batch().getId(), exception);
            RosterImportResponse response = transactionTemplate.execute(status -> {
                RosterImportBatch completed = batchService.complete(work.batch(), RosterImportStatus.FAILED,
                        0, 0, 0, RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name());
                RosterImportResponse failed = new RosterImportResponse(completed.getId(), RosterImportStatus.FAILED,
                        0, 0, 0, 0, 0, 0, List.of(), List.of(new RosterRowError(
                        0, "file", RosterErrorCode.ROSTER_TEMPLATE_MISMATCH,
                        "Quá trình import danh sách thất bại")));
                auditService.record(completed, failed);
                return failed;
            });
            if (response != null) {
                asyncResults.put(work.batch().getId(), response);
            }
        }
    }

    private RosterImportResponse processStartedImport(RosterImportWork work) {
        RosterImportRequest request = new RosterImportRequest(
                work.bookingId(),
                work.uploadedByUserId(),
                work.authorities(),
                new InMemoryMultipartFile(work.fileName(), work.contentType(), work.fileBytes()),
                work.reImportMode(),
                work.importScope());
        UUID schoolId = work.schoolId();
        Instant retentionExpiresAt = work.retentionExpiresAt();
        RosterImportBatch batch = batchService.findById(work.batch().getId());
        OperationPlan operationPlan = operationPlanRepository.findById(work.operationPlanId())
                .orElseThrow(() -> new AppException("OPPLAN_ROSTER_PLAN_MISSING",
                        "Operation plan is not available for roster import", HttpStatus.CONFLICT));

        long importStartedNanos = System.nanoTime();
        LOGGER.info("Roster import processing started batchId={} bookingId={} operationPlanId={} scope={} mode={} fileSizeBytes={}",
                batch.getId(), work.bookingId(), operationPlan.getId(), request.importScope(), request.reImportMode(),
                work.fileBytes().length);
        ParsedRosterWorkbook workbook;
        try {
            workbook = parseWorkbook(request, batch);
        } catch (RosterImportException exception) {
            long failedNanos = System.nanoTime();
            LOGGER.info("Roster import timings batchId={} bookingId={} operationPlanId={} mode={} status={} parseFailed=true parseMs={} totalMs={}",
                    batch.getId(), work.bookingId(), operationPlan.getId(), request.reImportMode(),
                    exception.getResponse().status(),
                    elapsedMillis(importStartedNanos, failedNanos),
                    elapsedMillis(importStartedNanos, failedNanos));
            throw exception;
        }
        long parsedNanos = System.nanoTime();
        List<RosterRow> rows = workbook.students();
        List<AccompanyingRow> accompanyingRows = workbook.accompanying();
        List<RosterRowError> errors = new ArrayList<>();
        List<String> softFieldWarnings = new ArrayList<>();
        Set<Integer> failedStudentRowNumbers = new HashSet<>();
        Set<Integer> failedAccompanyingRowNumbers = new HashSet<>();
        Map<String, ClassImportSummary> classSummary = new LinkedHashMap<>();
        Map<String, RoleImportSummary> roleSummary = new LinkedHashMap<>();
        List<BookingRosterService.BookingRosterRow> rosterRows = new ArrayList<>();
        List<BookingRosterService.BookingRosterUpdate> rosterUpdates = new ArrayList<>();
        List<BookingRosterAccompanyingService.AccompanyingPersistRow> accompanyingInserts = new ArrayList<>();
        List<BookingRosterAccompanyingService.AccompanyingUpdate> accompanyingUpdates = new ArrayList<>();
        int skippedRows = 0;
        int accompanyingSkippedRows = 0;
        RosterReImportMode mode = request.reImportMode();
        long existingIndexLoadedNanos = System.nanoTime();

        BookingVersion acceptedVersion = bookingVersionRepository.findByBooking_IdAndStatus(work.booking().getId(), BookingVersionStatus.ACCEPTED)
                .stream().findFirst().orElse(null);
        String targetGrade = work.booking().getTargetGrade();
        if (acceptedVersion != null) {
            List<RosterRowError> contractErrors = validateAcceptedContract(rows, targetGrade);
            if (!contractErrors.isEmpty()) {
                throwContractValidationFailure(work, rows.size(), accompanyingRows.size(), contractErrors);
            }
        }

        for (RosterRow row : rows) {
            List<RosterRowError> rowErrors = new ArrayList<>(rowValidator.validate(row));
            String rosterIdentityHash = null;
            if (rowErrors.isEmpty()) {
                rosterIdentityHash = identityService.rosterIdentityHash(operationPlan.getId(), schoolId, row);
            }
            if (!rowErrors.isEmpty()) {
                errors.addAll(rowErrors);
                failedStudentRowNumbers.add(row.rowNumber());
                continue;
            }
            collectSoftFieldWarnings(row, softFieldWarnings);

            String normalizedClassName = classNameNormalizer.normalize(row.className());
            String studentCodeHash = identityService.studentCodeHash(schoolId, row);
            String parentPhoneHash = identityService.parentPhoneHash(schoolId, row.parentPhone());
            String parentEmailHash = identityService.parentEmailHash(row.parentEmail());
            String identityNumberHash = identityService.identityNumberHash(schoolId, row);
            String fallbackKeyHash = identityService.fallbackKeyHash(operationPlan.getId(), row);
            BookingRosterService.BookingRosterRow rosterRow = new BookingRosterService.BookingRosterRow(
                    operationPlan, schoolId, batch, row, normalizedClassName, studentCodeHash, rosterIdentityHash,
                    parentPhoneHash, parentEmailHash, identityNumberHash, fallbackKeyHash, retentionExpiresAt);

            rosterRows.add(rosterRow);
            incrementClassSummary(classSummary, row, normalizedClassName);
        }

        for (AccompanyingRow row : accompanyingRows) {
            List<RosterRowError> rowErrors = new ArrayList<>(accompanyingRowValidator.validate(row));
            if (!rowErrors.isEmpty()) {
                errors.addAll(rowErrors);
                failedAccompanyingRowNumbers.add(row.rowNumber());
                continue;
            }

            String phoneHash = identityService.accompanyingPhoneHash(row.phone());
            String accompanyingIdentityHash = identityService.accompanyingIdentityHash(
                    operationPlan.getId(), row.participantRole(), row.fullName(), row.phone());
            BookingRosterAccompanyingService.AccompanyingPersistRow persistRow =
                    new BookingRosterAccompanyingService.AccompanyingPersistRow(
                            operationPlan, schoolId, batch, row, phoneHash, accompanyingIdentityHash, retentionExpiresAt);

            accompanyingInserts.add(persistRow);
            incrementRoleSummary(roleSummary, row);
        }
        long rowsPreparedNanos = System.nanoTime();

        if (mode == RosterReImportMode.REPLACE) {
            // Gộp 1 luồng import duy nhất (2026-07-24) — REPLACE không còn giới hạn theo scope,
            // ghi đè cả 2 danh sách hễ file mới có ít nhất 1 dòng hợp lệ cho danh sách đó (không
            // xoá danh sách mà file mới không đóng góp gì, tránh xoá nhầm khi file rỗng/lỗi).
            Instant deletedAt = Instant.now();
            boolean replaceStudents = !rosterRows.isEmpty()
                    || (!rows.isEmpty() && failedStudentRowNumbers.size() < rows.size());
            boolean replaceAccompanying = !accompanyingInserts.isEmpty()
                    || (!accompanyingRows.isEmpty() && failedAccompanyingRowNumbers.size() < accompanyingRows.size());
            if (replaceStudents) {
                // Student IDs are recreated below. Old active vehicle-roster rows must be closed first;
                // otherwise they continue to count toward a vehicle after the source student is soft-deleted.
                vehicleAssignmentService.clearActiveStudentAssignments(operationPlan.getId(), deletedAt);
                bookingRosterService.markActiveRowsDeleted(operationPlan.getId(), deletedAt);
            }
            if (replaceAccompanying) {
                // REPLACE PH/GVCN/GV từ file trường — không xoá TOUR_GUIDE đã gán xe (Ops).
                accompanyingService.markActiveRowsDeleted(operationPlan.getId(), deletedAt);
            }
        }

        bookingRosterService.updateRows(rosterUpdates);
        List<UUID> createdStudentIds = bookingRosterService.createRows(rosterRows);
        accompanyingService.updateRows(accompanyingUpdates);
        List<UUID> createdAccompanyingIds = accompanyingService.createRows(accompanyingInserts);
        long rosterPersistedNanos = System.nanoTime();

        UUID actorId = request.uploadedByUserId();
        List<RosterStudentMedicalService.ImportMedicalRow> medicalRows = new ArrayList<>();
        for (BookingRosterService.BookingRosterUpdate update : rosterUpdates) {
            RosterRow source = update.row().rosterRow();
            medicalRows.add(new RosterStudentMedicalService.ImportMedicalRow(
                    update.existing().getId(),
                    source.foodAllergies(),
                    source.medicalSeverity(),
                    source.dietaryRestrictions()));
        }
        for (int i = 0; i < rosterRows.size(); i++) {
            RosterRow source = rosterRows.get(i).rosterRow();
            medicalRows.add(new RosterStudentMedicalService.ImportMedicalRow(
                    createdStudentIds.get(i),
                    source.foodAllergies(),
                    source.medicalSeverity(),
                    source.dietaryRestrictions()));
        }
        medicalService.upsertBatchFromImport(medicalRows, actorId);
        long medicalPersistedNanos = System.nanoTime();

        List<RosterVehicleAssignmentService.LabeledPerson> labeledStudents = new ArrayList<>();
        for (BookingRosterService.BookingRosterUpdate update : rosterUpdates) {
            RosterRow source = update.row().rosterRow();
            labeledStudents.add(new RosterVehicleAssignmentService.LabeledPerson(
                    update.existing().getId(), source.vehicleLabel(), source.vehicleType()));
        }
        for (int i = 0; i < rosterRows.size(); i++) {
            RosterRow source = rosterRows.get(i).rosterRow();
            labeledStudents.add(new RosterVehicleAssignmentService.LabeledPerson(
                    createdStudentIds.get(i), source.vehicleLabel(), source.vehicleType()));
        }
        List<RosterVehicleAssignmentService.LabeledPerson> labeledAdults = new ArrayList<>();
        for (BookingRosterAccompanyingService.AccompanyingUpdate update : accompanyingUpdates) {
            labeledAdults.add(new RosterVehicleAssignmentService.LabeledPerson(
                    update.existing().getId(), update.row().row().vehicleLabel(), null));
        }
        for (int i = 0; i < accompanyingInserts.size(); i++) {
            labeledAdults.add(new RosterVehicleAssignmentService.LabeledPerson(
                    createdAccompanyingIds.get(i), accompanyingInserts.get(i).row().vehicleLabel(), null));
        }
        List<RosterVehicleAssignmentService.ClassVehicleMapping> classMappings = workbook.classVehicleMappings()
                .stream()
                .map(m -> new RosterVehicleAssignmentService.ClassVehicleMapping(
                        m.classNames(), m.vehicleLabel(), m.vehicleType()))
                .toList();
        RosterVehicleAssignmentService.AssignmentResult vehicleResult = vehicleAssignmentService.applyFromImport(
                operationPlan.getId(), actorId, labeledStudents, labeledAdults, classMappings);

        long rowsPersistedNanos = System.nanoTime();

        int insertedRows = rosterRows.size();
        int updatedRows = rosterUpdates.size();
        int accompanyingInserted = accompanyingInserts.size();
        int accompanyingUpdated = accompanyingUpdates.size();
        int studentSuccess = insertedRows + updatedRows + skippedRows;
        int accompanyingSuccess = accompanyingInserted + accompanyingUpdated + accompanyingSkippedRows;
        int successRows = studentSuccess + accompanyingSuccess;
        int failedRows = failedStudentRowNumbers.size() + failedAccompanyingRowNumbers.size();
        int totalRows = workbook.totalRows();
        RosterImportStatus status;
        if (totalRows == 0 && !workbook.classVehicleMappings().isEmpty()) {
            status = vehicleResult.vehicleAssignmentsApplied() > 0 || vehicleResult.vehiclesCreated() > 0
                    ? RosterImportStatus.SUCCESS
                    : RosterImportStatus.FAILED;
            if (status == RosterImportStatus.SUCCESS) {
                successRows = 1;
            }
        } else {
            status = resolveStatus(totalRows, successRows);
        }
        String failureCode = status == RosterImportStatus.FAILED ? RosterErrorCode.ROSTER_ALL_ROWS_INVALID.name() : null;
        RosterImportBatch completed = batchService.complete(batch, status, totalRows, successRows, failedRows,
                failureCode);
        RosterImportResponse response = new RosterImportResponse(
                completed.getId(),
                status,
                totalRows,
                successRows,
                failedRows,
                insertedRows,
                updatedRows,
                skippedRows,
                accompanyingRows.size(),
                accompanyingSuccess,
                failedAccompanyingRowNumbers.size(),
                accompanyingInserted,
                accompanyingUpdated,
                accompanyingSkippedRows,
                vehicleResult.vehiclesCreated(),
                vehicleResult.vehicleAssignmentsApplied(),
                List.copyOf(classSummary.values()),
                List.copyOf(roleSummary.values()),
                List.copyOf(errors),
                List.of(),
                vehicleResult.vehicleLabelWarnings(),
                List.copyOf(softFieldWarnings));
        auditService.record(completed, response);
        LOGGER.info("Roster import timings batchId={} bookingId={} operationPlanId={} mode={} status={} totalRows={} successRows={} failedRows={} insertRows={} updateRows={} skipRows={} accompanyingInsert={} accompanyingUpdate={} accompanyingSkip={} parseMs={} existingIndexMs={} prepareMs={} rosterPersistMs={} medicalMs={} vehicleMs={} persistMs={} totalMs={}",
                completed.getId(), work.bookingId(), operationPlan.getId(), mode, status, totalRows, successRows,
                failedRows, insertedRows, updatedRows, skippedRows, accompanyingInserted, accompanyingUpdated,
                accompanyingSkippedRows,
                elapsedMillis(importStartedNanos, parsedNanos),
                elapsedMillis(parsedNanos, existingIndexLoadedNanos),
                elapsedMillis(existingIndexLoadedNanos, rowsPreparedNanos),
                elapsedMillis(rowsPreparedNanos, rosterPersistedNanos),
                elapsedMillis(rosterPersistedNanos, medicalPersistedNanos),
                elapsedMillis(medicalPersistedNanos, rowsPersistedNanos),
                elapsedMillis(rowsPreparedNanos, rowsPersistedNanos),
                elapsedMillis(importStartedNanos, System.nanoTime()));
        if (status == RosterImportStatus.FAILED) {
            throw new RosterImportException("Tất cả các dòng dữ liệu đều không hợp lệ", HttpStatus.BAD_REQUEST, response);
        }
        maybePublishRosterConfirmRequested(work, operationPlan, status);
        return response;
    }

    private void maybePublishRosterConfirmRequested(
            RosterImportWork work, OperationPlan operationPlan, RosterImportStatus status) {
        if (status != RosterImportStatus.SUCCESS && status != RosterImportStatus.PARTIAL_SUCCESS) {
            return;
        }
        Booking booking = work.booking();
        if (booking == null || booking.getChannel() != BookingChannel.ONLINE) {
            return;
        }
        if (operationPlan.getSchoolRosterConfirmedAt() != null) {
            return;
        }
        // School-rep importing their own roster does not need a "please confirm" push.
        boolean opsImporter = work.authorities().contains("OPERATIONPLAN_MANAGE")
                || work.authorities().contains("BOOKING_MANAGE")
                || work.authorities().contains("OPERATIONPLAN_APPROVE");
        if (!opsImporter) {
            return;
        }
        eventPublisher.publishEvent(new OperationPlanEvents.RosterConfirmRequested(
                operationPlan.getId(), booking.getId(), work.uploadedByUserId(), Instant.now()));
    }

    private OperationPlan ensureOperationPlan(Booking booking) {
        return operationPlanRepository.findByBookingId(booking.getId()).orElseGet(() -> {
            // Ưu tiên bản ACCEPTED (đúng bản đã ký hợp đồng); "mới nhất theo số" chỉ là fallback phòng
            // hờ — createProposal() chặn tạo version mới sau khi booking rời PENDING/IN_CONSULTATION
            // nên trong luồng bình thường 2 cách chọn trùng nhau, nhưng ACCEPTED tường minh và đúng ý
            // hơn khi có version bị VOID/từ chối nằm sau version đã accept.
            UUID bookingVersionId = bookingVersionRepository
                    .findByBooking_IdAndStatus(booking.getId(), BookingVersionStatus.ACCEPTED)
                    .map(BookingVersion::getId)
                    .or(() -> bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(booking.getId()).stream()
                            .findFirst()
                            .map(BookingVersion::getId))
                    .orElseThrow(() -> new AppException("OPPLAN_ROSTER_VERSION_MISSING",
                            "Booking version is missing for roster import", HttpStatus.CONFLICT));
            return operationPlanService.ensureForConfirmedBooking(booking.getId(), bookingVersionId);
        });
    }

    private void incrementClassSummary(Map<String, ClassImportSummary> classSummary, RosterRow row,
            String normalizedClassName) {
            classSummary.compute(normalizedClassName, (key, existing) -> existing == null
                    ? new ClassImportSummary(row.className().trim(), normalizedClassName, 1)
                    : existing.incrementStudentCount());
    }

    // 2026-08-21: student/teacher/parent count checks were restored here (regression — the grade
    // check survived an unrelated GPS-removal commit but these 3 didn't) to match
    // RosterImportServiceTest's then-current coverage of "reject whole import when the file's
    // counts exceed the accepted contract's" with ROSTER_CONTRACT_{STUDENT,TEACHER,PARENT}_COUNT_MISMATCH.
    //
    // 2026-08-22 — SUPERSEDED, removed again: the very next upstream commit (adult-pricing
    // feature — see ProposalMoney, V104__booking_version_adult_unit_prices.sql) deliberately
    // renamed RosterImportServiceTest's rejectsWholeImportWhenAcceptedContractCountIsExceeded to
    // allowsImportWhenAcceptedContractCountIsExceeded and inverted its assertions (now expects
    // SUCCESS, not a thrown exception). Exceeding the accepted headcount is apparently now a
    // billing concern (extra adult-unit pricing), not an import-blocking one. Only the grade
    // check remains authoritative — see rejectsWholeImportWhenStudentClassIsOutsideBookedGrade,
    // still present and still asserting a hard block.
    private List<RosterRowError> validateAcceptedContract(List<RosterRow> rows,
                                                            String targetGrade) {
        List<RosterRowError> errors = new ArrayList<>();
        if (targetGrade != null && !targetGrade.isBlank()) {
            rows.stream()
                    .filter(row -> !belongsToTargetGrade(row.className(), targetGrade))
                    .forEach(row -> errors.add(new RosterRowError(row.rowNumber(), "className",
                            RosterErrorCode.ROSTER_CONTRACT_GRADE_MISMATCH,
                            "Lớp không thuộc khối đã đăng ký cho booking này")));
        }
        return errors;
    }

    private boolean belongsToTargetGrade(String className, String targetGrade) {
        String rowGrade = classNameNormalizer.extractGrade(className);
        if (rowGrade == null) {
            return false;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\d+").matcher(targetGrade);
        while (matcher.find()) {
            if (rowGrade.equals(matcher.group())) {
                return true;
            }
        }
        return false;
    }

    private void throwContractValidationFailure(RosterImportWork work, int studentRows, int accompanyingRows,
                                                List<RosterRowError> errors) {
        RosterImportBatch completed = batchService.complete(work.batch(), RosterImportStatus.FAILED,
                studentRows, 0, studentRows, errors.get(0).code().name());
        RosterImportResponse response = new RosterImportResponse(completed.getId(), RosterImportStatus.FAILED,
                studentRows, 0, studentRows, 0, 0, 0,
                accompanyingRows, 0, accompanyingRows, 0, 0, 0,
                List.of(), List.of(), errors, List.of());
        auditService.record(completed, response);
        throw new RosterImportException("Danh sách học sinh không khớp khối lớp đã đăng ký", HttpStatus.CONFLICT, response);
    }

    private void incrementRoleSummary(Map<String, RoleImportSummary> roleSummary, AccompanyingRow row) {
        String role = row.participantRole().name();
        roleSummary.compute(role, (key, existing) -> existing == null
                ? new RoleImportSummary(role, 1)
                : existing.incrementAdultCount());
    }

    private ParsedRosterWorkbook parseWorkbook(RosterImportRequest request, RosterImportBatch batch) {
        try {
            return rosterFileParser.parseWorkbookContent(request.file(), request.importScope());
        } catch (AppException exception) {
            RosterImportBatch completed = batchService.complete(batch, RosterImportStatus.FAILED,
                    0, 0, 0, exception.getCode());
            List<String> missingHeaders = exception instanceof RosterTemplateException templateException
                    ? templateException.getMissingHeaders()
                    : List.of();
            RosterImportResponse response = new RosterImportResponse(completed.getId(), RosterImportStatus.FAILED,
                    0, 0, 0, 0, 0, 0, List.of(), List.of(new RosterRowError(
                    0, "file", rosterErrorCode(exception), exception.getMessage())), missingHeaders);
            auditService.record(completed, response);
            throw new RosterImportException(exception.getMessage(), exception.getStatus(), response);
        }
    }

    private void collectSoftFieldWarnings(RosterRow row, List<String> softFieldWarnings) {
        List<String> missing = new ArrayList<>();
        if (row.studentCode() == null || row.studentCode().isBlank()) {
            missing.add("mã HS");
        }
        // Mã định danh là cột bắt buộc trên template; vẫn soft-warn nếu ô trống trên dòng HS.
        if (row.identityNumber() == null || row.identityNumber().isBlank()) {
            missing.add("mã định danh (ô trống)");
        }
        if (row.gender() == null || row.gender().isBlank()) {
            missing.add("giới tính");
        }
        if (!missing.isEmpty()) {
            softFieldWarnings.add("Dòng " + row.rowNumber() + ": thiếu " + String.join(", ", missing)
                    + " (vẫn import được)");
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
                    "Không thể đọc dữ liệu file", HttpStatus.BAD_REQUEST);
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

    private long elapsedMillis(long startedNanos, long finishedNanos) {
        return (finishedNanos - startedNanos) / 1_000_000L;
    }

    private RosterImportResponse toBatchResponse(RosterImportBatch batch) {
        return new RosterImportResponse(batch.getId(), batch.getStatus(), batch.getTotalRows(),
                batch.getSuccessRows(), batch.getFailedRows(), batch.getSuccessRows(), 0, 0, List.of(), List.of());
    }

    private record RosterImportWork(
            UUID bookingId,
            UUID uploadedByUserId,
            Set<String> authorities,
            String fileName,
            String contentType,
            RosterReImportMode reImportMode,
            RosterImportScope importScope,
            UUID operationPlanId,
            Booking booking,
            UUID schoolId,
            Instant retentionExpiresAt,
            byte[] fileBytes,
            RosterImportBatch batch) {
        private RosterImportWork {
            authorities = authorities == null ? Set.of() : Set.copyOf(authorities);
            importScope = importScope == null ? RosterImportScope.STUDENTS : importScope;
            fileBytes = Objects.requireNonNull(fileBytes).clone();
        }
    }

    private record InMemoryMultipartFile(String originalFilename, String contentType, byte[] bytes)
            implements MultipartFile {
        private InMemoryMultipartFile {
            bytes = Objects.requireNonNull(bytes).clone();
        }

        @Override
        public String getName() {
            return "file";
        }

        @Override
        public String getOriginalFilename() {
            return originalFilename;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public boolean isEmpty() {
            return bytes.length == 0;
        }

        @Override
        public long getSize() {
            return bytes.length;
        }

        @Override
        public byte[] getBytes() {
            return bytes.clone();
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(bytes);
        }

        @Override
        public void transferTo(java.io.File dest) throws IOException, IllegalStateException {
            java.nio.file.Files.write(dest.toPath(), bytes);
        }
    }
}
