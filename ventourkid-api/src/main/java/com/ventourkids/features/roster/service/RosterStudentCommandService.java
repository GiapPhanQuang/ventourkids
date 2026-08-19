package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.roster.config.RosterRetentionProperties;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.dto.RosterStudentResponse;
import com.ventourkids.features.roster.dto.UpsertRosterStudentRequest;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.repository.RosterImportBatchRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Manual create / update / soft-delete for roster students (school + operator),
 * with the same CONFIRMED + unlocked gates as Excel import.
 */
@Service
public class RosterStudentCommandService {
    private static final String PARENT_EMAIL_REGEX = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$";
    private static final String MANUAL_FILE_NAME = "manual-entry.xlsx";
    private static final String MANUAL_FILE_HASH = "MANUAL_ENTRY";
    private static final List<DateTimeFormatter> DOB_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("d/M/uuuu"),
            DateTimeFormatter.ofPattern("dd/MM/uuuu"),
            DateTimeFormatter.ofPattern("d-M-uuuu"),
            DateTimeFormatter.ofPattern("dd-MM-uuuu"));

    private final BookingRepository bookingRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final BookingRosterStudentRepository studentRepository;
    private final RosterImportBatchRepository batchRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final StudentIdentityService identityService;
    private final RosterRowValidator rowValidator;
    private final RosterRetentionProperties retentionProperties;
    private final RosterStudentQueryService queryService;

    public RosterStudentCommandService(
            BookingRepository bookingRepository,
            BookingVersionRepository bookingVersionRepository,
            OperationPlanRepository operationPlanRepository,
            BookingRosterStudentRepository studentRepository,
            RosterImportBatchRepository batchRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            StudentIdentityService identityService,
            RosterRowValidator rowValidator,
            RosterRetentionProperties retentionProperties,
            RosterStudentQueryService queryService) {
        this.bookingRepository = bookingRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.studentRepository = studentRepository;
        this.batchRepository = batchRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.identityService = identityService;
        this.rowValidator = rowValidator;
        this.retentionProperties = retentionProperties;
        this.queryService = queryService;
    }

    @Transactional
    public RosterStudentResponse create(UUID bookingId, UpsertRosterStudentRequest request, UUID actorId) {
        Context ctx = loadEditableContext(bookingId);
        RosterRow row = toRosterRow(nextRowNumber(ctx.plan().getId()), request);
        validateRowOrThrow(row);

        BookingVersion acceptedVersion = bookingVersionRepository.findByBooking_IdAndStatus(ctx.booking().getId(), BookingVersionStatus.ACCEPTED)
                .orElse(null);
        if (acceptedVersion != null) {
            long currentStudents = studentRepository.countByOperationPlan_IdAndRosterStatus(ctx.plan().getId(), RosterStatus.ACTIVE);
            if (currentStudents >= acceptedVersion.getNumberOfStudents()) {
                throw new AppException(RosterErrorCode.ROSTER_CONTRACT_STUDENT_COUNT_MISMATCH.name(),
                        "Số lượng học sinh vượt quá giới hạn trên hợp đồng", HttpStatus.CONFLICT);
            }
        }

        String identityHash = identityService.rosterIdentityHash(ctx.plan().getId(), ctx.schoolId(), row);
        assertNoDuplicate(ctx.plan().getId(), identityHash, null);

        RosterImportBatch batch = ensureManualBatch(ctx.booking(), ctx.schoolId(), actorId);
        Instant retention = retentionDeadline(ctx.booking());
        BookingRosterStudent student = new BookingRosterStudent(
                ctx.plan(),
                ctx.schoolId(),
                batch,
                row.rowNumber(),
                row.fullName(),
                row.dateOfBirth() == null ? null : row.dateOfBirth().toString(),
                row.gender(),
                identityService.studentCodeHash(ctx.schoolId(), row),
                identityHash,
                row.className().trim(),
                normalizeClassName(row.className()),
                row.parentName(),
                row.parentPhone(),
                identityService.parentPhoneHash(ctx.schoolId(), row.parentPhone()),
                row.parentEmail(),
                identityService.identityNumberHash(ctx.schoolId(), row),
                identityService.fallbackKeyHash(ctx.plan().getId(), row),
                row.notes(),
                retention);
        studentRepository.save(student);
        return queryService.getDetail(bookingId, student.getId());
    }

    @Transactional
    public RosterStudentResponse update(UUID bookingId, UUID studentId, UpsertRosterStudentRequest request) {
        Context ctx = loadEditableContext(bookingId);
        BookingRosterStudent existing = studentRepository.findByIdAndOperationPlan_Id(studentId, ctx.plan().getId())
                .orElseThrow(() -> new AppException("ROSTER_STUDENT_NOT_FOUND",
                        "Roster student not found", HttpStatus.NOT_FOUND));
        if (existing.getRosterStatus() != RosterStatus.ACTIVE) {
            throw new AppException("ROSTER_STUDENT_NOT_ACTIVE",
                    "Chỉ có thể cập nhật học sinh đang hoạt động", HttpStatus.CONFLICT);
        }

        RosterRow row = toRosterRow(existing.getRowNumber(), request);
        // Allow update without re-supplying identityNumber/studentCode when hashes already exist.
        if (!StringUtils.hasText(row.studentCode()) && !StringUtils.hasText(row.identityNumber())
                && (existing.getStudentCodeHash() != null || existing.getIdentityNumberHash() != null)) {
            // Skip identity-fallback validator by using a temporary identity marker for validation only.
            RosterRow validationRow = new RosterRow(
                    row.rowNumber(),
                    row.fullName(),
                    existing.getStudentCodeHash() != null ? "KEEP" : null,
                    existing.getIdentityNumberHash() != null ? "KEEP" : row.identityNumber(),
                    row.dateOfBirth(),
                    row.gender(),
                    row.parentName(),
                    row.parentPhone(),
                    row.parentEmail(),
                    row.className(),
                    row.notes(),
                    null,
                    null,
                    null,
                    null,
                    null);
            validateRowOrThrow(validationRow);
        } else {
            validateRowOrThrow(row);
        }

        IdentityHashes hashes = resolveHashes(ctx, existing, row);
        assertNoDuplicate(ctx.plan().getId(), hashes.rosterIdentityHash(), existing.getId());

        Instant retention = retentionDeadline(ctx.booking());
        existing.updateFromImport(
                existing.getImportBatch(),
                existing.getRowNumber(),
                row.fullName(),
                row.dateOfBirth() == null ? null : row.dateOfBirth().toString(),
                row.gender(),
                hashes.studentCodeHash(),
                hashes.rosterIdentityHash(),
                row.className().trim(),
                normalizeClassName(row.className()),
                row.parentName(),
                row.parentPhone(),
                identityService.parentPhoneHash(ctx.schoolId(), row.parentPhone()),
                row.parentEmail(),
                hashes.identityNumberHash(),
                identityService.fallbackKeyHash(ctx.plan().getId(), row),
                // Staff must not overwrite the note on update: it is initialised at import
                // and only the parent updates it afterwards. Preserve the existing value.
                existing.getNotes(),
                retention);
        studentRepository.save(existing);
        return queryService.getDetail(bookingId, existing.getId());
    }

    @Transactional
    public void softDelete(UUID bookingId, UUID studentId) {
        Context ctx = loadEditableContext(bookingId);
        BookingRosterStudent existing = studentRepository.findByIdAndOperationPlan_Id(studentId, ctx.plan().getId())
                .orElseThrow(() -> new AppException("ROSTER_STUDENT_NOT_FOUND",
                        "Roster student not found", HttpStatus.NOT_FOUND));
        Instant now = Instant.now();
        existing.markDeleted(now);
        studentRepository.save(existing);

        vehicleRosterRepository
                .findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(ctx.plan().getId(), studentId)
                .ifPresent(assignment -> {
                    assignment.unassign(now);
                    vehicleRosterRepository.save(assignment);
                });
    }

    private IdentityHashes resolveHashes(Context ctx, BookingRosterStudent existing, RosterRow row) {
        boolean hasNewCode = StringUtils.hasText(row.studentCode());
        boolean hasNewIdentity = StringUtils.hasText(row.identityNumber());
        if (hasNewCode || hasNewIdentity) {
            return new IdentityHashes(
                    identityService.studentCodeHash(ctx.schoolId(), row),
                    identityService.identityNumberHash(ctx.schoolId(), row),
                    identityService.rosterIdentityHash(ctx.plan().getId(), ctx.schoolId(), row));
        }
        if (existing.getStudentCodeHash() != null || existing.getIdentityNumberHash() != null) {
            return new IdentityHashes(
                    existing.getStudentCodeHash(),
                    existing.getIdentityNumberHash(),
                    existing.getRosterIdentityHash());
        }
        return new IdentityHashes(
                null,
                null,
                identityService.rosterIdentityHash(ctx.plan().getId(), ctx.schoolId(), row));
    }

    private void assertNoDuplicate(UUID planId, String identityHash, UUID excludeId) {
        Optional<BookingRosterStudent> conflict = studentRepository
                .findFirstByOperationPlan_IdAndRosterIdentityHashAndRosterStatus(
                        planId, identityHash, RosterStatus.ACTIVE);
        if (conflict.isPresent() && (excludeId == null || !excludeId.equals(conflict.get().getId()))) {
            throw new AppException(RosterErrorCode.ROSTER_DUPLICATE_STUDENT.name(),
                    "Đã tồn tại học sinh với mã định danh này trong danh sách", HttpStatus.CONFLICT);
        }
    }

    private void validateRowOrThrow(RosterRow row) {
        var errors = rowValidator.validate(row);
        if (!errors.isEmpty()) {
            throw new AppException(errors.get(0).code().name(), errors.get(0).message(), HttpStatus.BAD_REQUEST);
        }
    }

    private RosterRow toRosterRow(int rowNumber, UpsertRosterStudentRequest request) {
        String parentEmail = normalizeParentEmail(request.getParentEmail());
        return new RosterRow(
                rowNumber,
                blankToNull(request.getFullName()),
                blankToNull(request.getStudentCode()),
                blankToNull(request.getIdentityNumber()),
                parseDateOfBirth(request.getDateOfBirth()),
                blankToNull(request.getGender()),
                blankToNull(request.getParentName()),
                blankToNull(request.getParentPhone()),
                parentEmail,
                blankToNull(request.getClassName()),
                blankToNull(request.getNotes()),
                null,
                null,
                null,
                null,
                null);
    }

    private String normalizeParentEmail(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new AppException(RosterErrorCode.ROSTER_PARENT_EMAIL_REQUIRED.name(),
                    "Bắt buộc nhập email phụ huynh", HttpStatus.BAD_REQUEST);
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches(PARENT_EMAIL_REGEX)) {
            throw new AppException(RosterErrorCode.ROSTER_INVALID_PARENT_EMAIL.name(),
                    "Email phụ huynh không hợp lệ", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private LocalDate parseDateOfBirth(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new AppException(RosterErrorCode.ROSTER_INVALID_DATE_OF_BIRTH.name(),
                    "Bắt buộc nhập ngày sinh", HttpStatus.BAD_REQUEST);
        }
        String value = raw.trim();
        for (DateTimeFormatter formatter : DOB_FORMATS) {
            try {
                return LocalDate.parse(value, formatter);
            } catch (DateTimeParseException ignored) {
                // try next
            }
        }
        throw new AppException(RosterErrorCode.ROSTER_INVALID_DATE_OF_BIRTH.name(),
                "Ngày sinh không hợp lệ (sử dụng định dạng dd/MM/yyyy)", HttpStatus.BAD_REQUEST);
    }

    private Context loadEditableContext(UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException(RosterErrorCode.ROSTER_UNAUTHORIZED_BOOKING_ACCESS.name(),
                        "Booking is not available", HttpStatus.NOT_FOUND));
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new AppException(RosterErrorCode.ROSTER_BOOKING_NOT_CONFIRMED.name(),
                    "Chỉ được thay đổi danh sách sau khi booking đã được xác nhận", HttpStatus.CONFLICT);
        }
        OperationPlan plan = operationPlanRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found for booking", HttpStatus.NOT_FOUND));
        if (plan.getRosterLockedAt() != null) {
            throw new AppException(RosterErrorCode.ROSTER_LOCKED.name(),
                    "Danh sách đã chốt và không thể thay đổi", HttpStatus.CONFLICT);
        }
        return new Context(booking, plan, booking.getSchoolId());
    }

    private RosterImportBatch ensureManualBatch(Booking booking, UUID schoolId, UUID actorId) {
        Optional<RosterImportBatch> existing = batchRepository
                .findByBookingIdAndSchoolIdAndFileHash(booking.getId(), schoolId, MANUAL_FILE_HASH);
        if (existing.isPresent()) {
            return existing.get();
        }
        Instant retention = retentionDeadline(booking);
        RosterImportBatch batch = new RosterImportBatch(
                booking, schoolId, actorId, MANUAL_FILE_NAME, MANUAL_FILE_HASH, retention);
        batch.complete(RosterImportStatus.SUCCESS, 0, 0, 0, null);
        return batchRepository.save(batch);
    }

    private int nextRowNumber(UUID planId) {
        Integer max = studentRepository.findMaxRowNumberByOperationPlanId(planId);
        return (max == null ? 0 : max) + 1;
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

    private String normalizeClassName(String className) {
        return className == null ? "" : className.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private record Context(Booking booking, OperationPlan plan, UUID schoolId) {
    }

    private record IdentityHashes(String studentCodeHash, String identityNumberHash, String rosterIdentityHash) {
    }
}
