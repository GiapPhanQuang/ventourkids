package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.facevector.service.FaceEnrollmentStatusQuery;
import com.ventourkids.features.roster.dto.RosterStudentNoteResponse;
import com.ventourkids.features.roster.dto.RosterStudentPageResponse;
import com.ventourkids.features.roster.dto.RosterStudentResponse;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Reads booking roster students for UI list/filter views and detail decrypt.
 */
@Service
public class RosterStudentQueryService {
    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 1000;

    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final StudentIdentityService studentIdentityService;
    private final FaceEnrollmentStatusQuery faceEnrollmentStatusQuery;

    public RosterStudentQueryService(BookingRosterStudentRepository bookingRosterStudentRepository,
            OperationPlanRepository operationPlanRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            StudentIdentityService studentIdentityService,
            FaceEnrollmentStatusQuery faceEnrollmentStatusQuery) {
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.studentIdentityService = studentIdentityService;
        this.faceEnrollmentStatusQuery = faceEnrollmentStatusQuery;
    }

    /** Paginated internal list with decrypted PII for authorized roster/operation users. */
    @Transactional(readOnly = true)
    public RosterStudentPageResponse list(UUID bookingId,
                                          RosterStatus status,
                                          String className,
                                          String query,
                                          int page,
                                          int size) {
        UUID operationPlanId = operationPlanRepository.findByBookingId(bookingId)
                .map(plan -> plan.getId())
                .orElse(null);
        if (operationPlanId == null) {
            return emptyPage(page, size);
        }

        int pageNumber = Math.max(0, page);
        int pageSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        String normalizedClass = blankToNull(className);
        String normalizedQuery = blankToNull(query);
        String phoneHash = null;
        if (normalizedQuery != null && looksLikePhone(normalizedQuery)) {
            phoneHash = studentIdentityService.phoneLookupHash(normalizedQuery);
        }
        // ACTIVE list/count also includes ANONYMIZED so post-retention roster still shows headcount.
        boolean includeAnonymized = status == RosterStatus.ACTIVE;

        Page<BookingRosterStudent> result =
                bookingRosterStudentRepository.searchInternalPage(
                        operationPlanId,
                        status,
                        includeAnonymized,
                        normalizedClass,
                        normalizedQuery,
                        phoneHash,
                        PageRequest.of(pageNumber, pageSize));

        Map<UUID, UUID> vehicleIdByStudentId = vehicleRosterRepository
                .findByOperationPlanIdAndActiveTrue(operationPlanId).stream()
                .collect(Collectors.toMap(OperationVehicleRoster::getRosterStudentId,
                        OperationVehicleRoster::getOperationVehicleId, (a, b) -> a));

        Map<UUID, String> faceStatusByStudentId = faceEnrollmentStatusQuery.statusesFor(
                result.getContent().stream().map(BookingRosterStudent::getId).toList());

        List<RosterStudentResponse> content = result.getContent().stream()
                .map(student -> toListResponse(
                        student,
                        vehicleIdByStudentId.get(student.getId()),
                        faceStatusByStudentId.getOrDefault(student.getId(), FaceEnrollmentStatusQuery.NOT_ENROLLED)))
                .toList();

        List<String> classNames = bookingRosterStudentRepository.findDistinctClassNames(
                operationPlanId, status, includeAnonymized);
        long totalActive = bookingRosterStudentRepository.countByOperationPlan_IdAndRosterStatus(
                operationPlanId, RosterStatus.ACTIVE)
                + bookingRosterStudentRepository.countByOperationPlan_IdAndRosterStatus(
                operationPlanId, RosterStatus.ANONYMIZED);
        long faceEnrolledCount = faceEnrollmentStatusQuery.countEnrolledActive(operationPlanId);

        return new RosterStudentPageResponse(
                content,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                classNames,
                totalActive,
                faceEnrolledCount);
    }

    /**
     * Full student row with decrypted PII for detail modal.
     */
    @Transactional(readOnly = true)
    public RosterStudentResponse getDetail(UUID bookingId, UUID studentId) {
        UUID operationPlanId = operationPlanRepository.findByBookingId(bookingId)
                .map(plan -> plan.getId())
                .orElseThrow(() -> new AppException(
                        "ROSTER_STUDENT_NOT_FOUND",
                        "Roster student not found for booking",
                        HttpStatus.NOT_FOUND));

        BookingRosterStudent student = bookingRosterStudentRepository
                .findByIdAndOperationPlan_Id(studentId, operationPlanId)
                .orElseThrow(() -> new AppException(
                        "ROSTER_STUDENT_NOT_FOUND",
                        "Roster student not found",
                        HttpStatus.NOT_FOUND));

        UUID vehicleId = vehicleRosterRepository.findByOperationPlanIdAndActiveTrue(operationPlanId).stream()
                .filter(assignment -> studentId.equals(assignment.getRosterStudentId()))
                .map(OperationVehicleRoster::getOperationVehicleId)
                .findFirst()
                .orElse(null);

        return toDetailResponse(student, vehicleId, faceEnrollmentStatusQuery.statusFor(studentId));
    }

    /**
     * Decrypted notes for students that have special notes (opplan Notes tab).
     */
    @Transactional(readOnly = true)
    public List<RosterStudentNoteResponse> listSpecialNotes(UUID bookingId) {
        UUID operationPlanId = operationPlanRepository.findByBookingId(bookingId)
                .map(plan -> plan.getId())
                .orElse(null);
        if (operationPlanId == null) {
            return List.of();
        }
        Map<UUID, UUID> vehicleIdByStudentId = vehicleRosterRepository
                .findByOperationPlanIdAndActiveTrue(operationPlanId).stream()
                .collect(Collectors.toMap(OperationVehicleRoster::getRosterStudentId,
                        OperationVehicleRoster::getOperationVehicleId, (a, b) -> a));

        return bookingRosterStudentRepository
                .findWithNotesByOperationPlanIdAndStatus(operationPlanId, RosterStatus.ACTIVE)
                .stream()
                .filter(student -> StringUtils.hasText(student.getNotes()))
                .map(student -> new RosterStudentNoteResponse(
                        student.getId(),
                        student.getFullName(),
                        student.getFullNameMasked(),
                        student.getClassName(),
                        student.getNotes(),
                        vehicleIdByStudentId.get(student.getId())))
                .toList();
    }

    private RosterStudentResponse toListResponse(BookingRosterStudent student,
                                                 UUID operationVehicleId,
                                                 String faceEnrollmentStatus) {
        return new RosterStudentResponse(
                student.getId(),
                student.getBookingId(),
                student.getImportBatch().getId(),
                student.getRowNumber(),
                displayFullName(student),
                displayFullNameMasked(student),
                student.getDateOfBirth(),
                student.getGender(),
                student.getClassName(),
                student.getNormalizedClassName(),
                student.getParentName(),
                student.getParentPhone(),
                student.getParentPhoneMasked(),
                student.getParentEmail(),
                student.getNotes(),
                student.getRosterStatus(),
                student.getCreatedAt(),
                student.getUpdatedAt(),
                operationVehicleId,
                faceEnrollmentStatus);
    }

    private RosterStudentResponse toDetailResponse(BookingRosterStudent student,
                                                   UUID operationVehicleId,
                                                   String faceEnrollmentStatus) {
        return new RosterStudentResponse(
                student.getId(),
                student.getBookingId(),
                student.getImportBatch().getId(),
                student.getRowNumber(),
                displayFullName(student),
                displayFullNameMasked(student),
                student.getDateOfBirth(),
                student.getGender(),
                student.getClassName(),
                student.getNormalizedClassName(),
                student.getParentName(),
                student.getParentPhone(),
                student.getParentPhoneMasked(),
                student.getParentEmail(),
                student.getNotes(),
                student.getRosterStatus(),
                student.getCreatedAt(),
                student.getUpdatedAt(),
                operationVehicleId,
                faceEnrollmentStatus);
    }

    /** Hide purged ciphertext placeholder; UI falls back to masked / row label. */
    private String displayFullName(BookingRosterStudent student) {
        if (student.getRosterStatus() == RosterStatus.ANONYMIZED) {
            return null;
        }
        String fullName = student.getFullName();
        if ("ANONYMIZED".equalsIgnoreCase(fullName)) {
            return null;
        }
        return fullName;
    }

    private String displayFullNameMasked(BookingRosterStudent student) {
        if (student.getRosterStatus() == RosterStatus.ANONYMIZED) {
            Integer rowNumber = student.getRowNumber();
            return rowNumber == null ? "Đã ẩn danh" : "Học sinh " + rowNumber;
        }
        return student.getFullNameMasked();
    }

    private RosterStudentPageResponse emptyPage(int page, int size) {
        int pageNumber = Math.max(0, page);
        int pageSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        return new RosterStudentPageResponse(List.of(), pageNumber, pageSize, 0, 0, List.of(), 0, 0);
    }

    private String blankToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private boolean looksLikePhone(String value) {
        String digits = value.replaceAll("\\D", "");
        return digits.length() >= 8;
    }
}
