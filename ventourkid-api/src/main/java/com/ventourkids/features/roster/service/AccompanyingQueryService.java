package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.AccompanyingAdultResponse;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Reads accompanying adults for UI list/filter views.
 */
@Service
public class AccompanyingQueryService {
    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final OperationPlanRepository operationPlanRepository;

    public AccompanyingQueryService(BookingRosterAccompanyingRepository accompanyingRepository,
                                    OperationPlanRepository operationPlanRepository) {
        this.accompanyingRepository = accompanyingRepository;
        this.operationPlanRepository = operationPlanRepository;
    }

    @Transactional(readOnly = true)
    public List<AccompanyingAdultResponse> list(UUID bookingId, AccompanyingRosterStatus status, String query) {
        UUID operationPlanId = operationPlanRepository.findByBookingId(bookingId)
                .map(plan -> plan.getId())
                .orElse(null);
        if (operationPlanId == null) {
            return List.of();
        }
        List<BookingRosterAccompanying> adults;
        if (status == null) {
            adults = accompanyingRepository.findByOperationPlan_Id(operationPlanId);
        } else if (status == AccompanyingRosterStatus.ACTIVE) {
            // Keep anonymized adults visible after retention, same as student roster.
            adults = new ArrayList<>(accompanyingRepository
                    .findByOperationPlan_IdAndRosterStatus(operationPlanId, AccompanyingRosterStatus.ACTIVE));
            adults.addAll(accompanyingRepository
                    .findByOperationPlan_IdAndRosterStatus(operationPlanId, AccompanyingRosterStatus.ANONYMIZED));
        } else {
            adults = accompanyingRepository.findByOperationPlan_IdAndRosterStatus(operationPlanId, status);
        }
        String normalizedQuery = normalize(query);

        return adults.stream()
                .filter(adult -> !StringUtils.hasText(normalizedQuery)
                        || normalize(displayFullName(adult)).contains(normalizedQuery)
                        || normalize(displayFullNameMasked(adult)).contains(normalizedQuery)
                        || normalize(adult.getPhone()).contains(normalizedQuery)
                        || normalize(adult.getPhoneMasked()).contains(normalizedQuery)
                        || normalize(adult.getAssignedClassName()).contains(normalizedQuery)
                        || normalize(adult.getParticipantRole().name()).contains(normalizedQuery))
                .sorted(Comparator.comparing((BookingRosterAccompanying adult) -> adult.getParticipantRole().name())
                        .thenComparing(adult -> adult.getRowNumber() == null ? 0 : adult.getRowNumber()))
                .map(this::toResponse)
                .toList();
    }

    public AccompanyingAdultResponse toResponse(BookingRosterAccompanying adult) {
        return new AccompanyingAdultResponse(
                adult.getId(),
                adult.getBookingId(),
                adult.getImportBatch() == null ? null : adult.getImportBatch().getId(),
                adult.getRowNumber(),
                adult.getParticipantRole(),
                displayFullName(adult),
                displayFullNameMasked(adult),
                adult.getPhone(),
                adult.getPhoneMasked(),
                adult.getEmail(),
                adult.getAssignedClassName(),
                adult.getOperationVehicleId(),
                adult.getRosterStatus(),
                adult.getAccountProvisionStatus(),
                adult.getUserProfileId(),
                adult.getCreatedAt(),
                adult.getUpdatedAt());
    }

    private String displayFullName(BookingRosterAccompanying adult) {
        if (adult.getRosterStatus() == AccompanyingRosterStatus.ANONYMIZED) {
            return null;
        }
        String fullName = adult.getFullName();
        if ("ANONYMIZED".equalsIgnoreCase(fullName)) {
            return null;
        }
        return fullName;
    }

    private String displayFullNameMasked(BookingRosterAccompanying adult) {
        if (adult.getRosterStatus() == AccompanyingRosterStatus.ANONYMIZED) {
            Integer rowNumber = adult.getRowNumber();
            return rowNumber == null ? "Đã ẩn danh" : "Người đi kèm " + rowNumber;
        }
        return adult.getFullNameMasked();
    }

    private String normalize(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
