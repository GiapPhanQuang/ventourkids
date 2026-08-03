package com.ventourkids.features.tourclosing.repository;

import com.ventourkids.features.tourclosing.entity.TourClosingChecklist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TourClosingChecklistRepository extends JpaRepository<TourClosingChecklist, UUID> {
    Optional<TourClosingChecklist> findByOperationPlanId(UUID operationPlanId);
}
