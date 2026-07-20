package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OperationPlanRepository extends JpaRepository<OperationPlan, UUID> {
    Optional<OperationPlan> findByBookingId(UUID bookingId);

    /** Hàng đợi self-claim (ADR-OPPLAN-operator-self-claim §Decision 2) — plan PENDING_PLANNING chưa ai nhận. */
    List<OperationPlan> findByStatusAndLeadOperatorStaffProfileIdIsNullOrderByPlannedDateAsc(
            OperationPlanStatus status);

    /** "Của tôi" — plan mà operator hiện là lead. */
    List<OperationPlan> findByLeadOperatorStaffProfileIdOrderByPlannedDateAsc(UUID leadOperatorStaffProfileId);

    List<OperationPlan> findByStatusOrderByPlannedDateAsc(OperationPlanStatus status);
}
