package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.dto.CreatePrepTaskRequest;
import com.ventourkids.management.operationplan.dto.OperationPrepTaskResponse;
import com.ventourkids.management.operationplan.dto.UpdatePrepTaskStatusRequest;

import java.util.List;
import java.util.UUID;

/** Danh sách/thêm(MANUAL)/đổi status prep-task (EDS-002 §2/§4/§7). */
public interface OperationPrepTaskService {
    List<OperationPrepTaskResponse> findByPlan(UUID planId);

    OperationPrepTaskResponse create(UUID planId, CreatePrepTaskRequest req, UUID actorAccountId);

    OperationPrepTaskResponse updateStatus(UUID planId, UUID taskId, UpdatePrepTaskStatusRequest req,
            UUID actorAccountId);

    /**
     * Idempotent: when prep_tasks is empty, seed a standard important checklist so G-PREP
     * is actionable without Ops creating tasks by hand.
     */
    int seedDefaultPrepTasksIfEmpty(UUID planId);
}
