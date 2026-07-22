package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterStudentResponse;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Reads booking roster students for UI list/filter views.
 */
@Service
public class RosterStudentQueryService {
    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;

    public RosterStudentQueryService(BookingRosterStudentRepository bookingRosterStudentRepository,
            OperationPlanRepository operationPlanRepository,
            OperationVehicleRosterRepository vehicleRosterRepository) {
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
    }

    @Transactional(readOnly = true)
    public List<RosterStudentResponse> list(UUID bookingId, RosterStatus status, String className, String query) {
        UUID operationPlanId = operationPlanRepository.findByBookingId(bookingId)
                .map(plan -> plan.getId())
                .orElse(null);
        if (operationPlanId == null) {
            return List.of();
        }
        List<BookingRosterStudent> students = status == null
                ? bookingRosterStudentRepository.findByOperationPlan_Id(operationPlanId)
                : bookingRosterStudentRepository.findByOperationPlan_IdAndRosterStatus(operationPlanId, status);
        String normalizedClass = normalize(className);
        String normalizedQuery = normalize(query);
        Map<UUID, UUID> vehicleByStudentId = vehicleRosterRepository.findByOperationPlanIdAndActiveTrue(operationPlanId)
                .stream()
                .collect(Collectors.toMap(
                        OperationVehicleRoster::getRosterStudentId,
                        OperationVehicleRoster::getOperationVehicleId,
                        (left, right) -> left));

        return students.stream()
                .filter(student -> !StringUtils.hasText(normalizedClass)
                        || normalize(student.getClassName()).contains(normalizedClass)
                        || normalize(student.getNormalizedClassName()).contains(normalizedClass))
                .filter(student -> !StringUtils.hasText(normalizedQuery)
                        || normalize(student.getFullName()).contains(normalizedQuery)
                        || normalize(student.getFullNameMasked()).contains(normalizedQuery)
                        || normalize(student.getParentPhone()).contains(normalizedQuery)
                        || normalize(student.getParentPhoneMasked()).contains(normalizedQuery))
                .sorted(Comparator.comparing(BookingRosterStudent::getClassName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(BookingRosterStudent::getRowNumber))
                .map(student -> toResponse(student, vehicleByStudentId.get(student.getId())))
                .toList();
    }

    private RosterStudentResponse toResponse(BookingRosterStudent student, UUID operationVehicleId) {
        return new RosterStudentResponse(
                student.getId(),
                student.getBookingId(),
                student.getImportBatch().getId(),
                student.getRowNumber(),
                student.getFullName(),
                student.getFullNameMasked(),
                student.getDateOfBirth(),
                student.getGender(),
                student.getClassName(),
                student.getNormalizedClassName(),
                student.getParentName(),
                student.getParentPhone(),
                student.getParentPhoneMasked(),
                student.getNotes(),
                student.getRosterStatus(),
                student.getCreatedAt(),
                student.getUpdatedAt(),
                operationVehicleId);
    }

    private String normalize(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
