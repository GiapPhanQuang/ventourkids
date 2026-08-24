package com.ventourkids.features.tourclosing.repository;

import com.ventourkids.features.tourclosing.entity.TourSettlement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TourSettlementRepository extends JpaRepository<TourSettlement, UUID> {
    Optional<TourSettlement> findByOperationPlanId(UUID operationPlanId);
}
