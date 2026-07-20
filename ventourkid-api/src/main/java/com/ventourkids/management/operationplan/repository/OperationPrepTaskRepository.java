package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationPrepTask;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskSource;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OperationPrepTaskRepository extends JpaRepository<OperationPrepTask, UUID> {
    boolean existsByOperationPlanIdAndSource(UUID operationPlanId, OperationPrepTaskSource source);

    List<OperationPrepTask> findByOperationPlanIdOrderByCreatedAtAsc(UUID operationPlanId);

    /** Gate G-PREP (EDS-002 §6): task important=true chưa DONE (và chưa NOT_APPLICABLE) chặn READY. */
    List<OperationPrepTask> findByOperationPlanIdAndImportantTrueAndStatusNotIn(
            UUID operationPlanId, List<OperationPrepTaskStatus> excludedStatuses);
}
