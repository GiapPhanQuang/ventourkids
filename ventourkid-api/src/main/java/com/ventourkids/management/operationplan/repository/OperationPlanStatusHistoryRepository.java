package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationPlanStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OperationPlanStatusHistoryRepository extends JpaRepository<OperationPlanStatusHistory, UUID> {
    List<OperationPlanStatusHistory> findByOperationPlanIdOrderByOccurredAtAsc(UUID operationPlanId);
}
