package com.ventourkids.features.incident.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Maps mobile "tourId" (usually {@code operation_plans.id}) to persisted incident keys:
 * {@code tour_id} → {@code bookings.id}, {@code tour_instance_id} → {@code operation_plans.id}.
 */
@Service
public class IncidentTourContextResolver {

    private final OperationPlanRepository operationPlanRepository;
    private final BookingRepository bookingRepository;

    public IncidentTourContextResolver(OperationPlanRepository operationPlanRepository,
            BookingRepository bookingRepository) {
        this.operationPlanRepository = operationPlanRepository;
        this.bookingRepository = bookingRepository;
    }

    public TourContext resolve(UUID tourRef, UUID explicitTourInstanceId) {
        if (tourRef == null) {
            throw new AppException("INC_TOUR_REQUIRED", "Tour is required", HttpStatus.BAD_REQUEST);
        }

        return operationPlanRepository.findById(tourRef)
                .map(plan -> toContext(plan.getBookingId(),
                        explicitTourInstanceId != null ? explicitTourInstanceId : plan.getId(),
                        true))
                .orElseGet(() -> resolveBookingRef(tourRef, explicitTourInstanceId));
    }

    private TourContext resolveBookingRef(UUID bookingId, UUID explicitTourInstanceId) {
        if (!bookingRepository.existsById(bookingId)) {
            throw new AppException("INC_TOUR_NOT_FOUND", "Tour not found", HttpStatus.NOT_FOUND);
        }
        UUID operationPlanId = explicitTourInstanceId != null
                ? explicitTourInstanceId
                : operationPlanRepository.findByBookingId(bookingId).map(OperationPlan::getId).orElse(null);
        return toContext(bookingId, operationPlanId, false);
    }

    private static TourContext toContext(UUID bookingId, UUID operationPlanId, boolean incomingWasOperationPlan) {
        return new TourContext(bookingId, operationPlanId, incomingWasOperationPlan);
    }

    public record TourContext(UUID bookingId, UUID operationPlanId, boolean incomingWasOperationPlan) {
    }
}
