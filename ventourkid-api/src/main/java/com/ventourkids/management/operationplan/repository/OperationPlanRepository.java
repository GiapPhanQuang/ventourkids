package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OperationPlanRepository extends JpaRepository<OperationPlan, UUID> {
    Optional<OperationPlan> findByBookingId(UUID bookingId);
}
