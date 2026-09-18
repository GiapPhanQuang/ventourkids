package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OperationPlanRepository extends JpaRepository<OperationPlan, UUID> {
    Optional<OperationPlan> findByBookingId(UUID bookingId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select plan from OperationPlan plan where plan.id = :id")
    Optional<OperationPlan> findLockedById(@Param("id") UUID id);

    /** Hàng đợi self-claim (ADR-OPPLAN-operator-self-claim §Decision 2) — plan PENDING_PLANNING chưa ai nhận. */
    List<OperationPlan> findByStatusAndLeadOperatorStaffProfileIdIsNullOrderByPlannedDateAsc(
            OperationPlanStatus status);

    /** "Của tôi" — plan mà operator hiện là lead. */
    List<OperationPlan> findByLeadOperatorStaffProfileIdOrderByPlannedDateAsc(UUID leadOperatorStaffProfileId);

    List<OperationPlan> findByStatusOrderByPlannedDateAsc(OperationPlanStatus status);

    /**
     * Completed plans whose {@code updatedAt} is at/before the retention cutoff.
     * For COMPLETED plans, {@code updatedAt} is treated as completion time (set on COMPLETE transition).
     */
    List<OperationPlan> findByStatusAndUpdatedAtLessThanEqual(OperationPlanStatus status, Instant updatedAtBefore);
}
