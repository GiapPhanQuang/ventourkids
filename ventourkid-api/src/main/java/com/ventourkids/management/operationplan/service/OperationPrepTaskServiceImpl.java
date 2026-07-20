package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.operationplan.dto.CreatePrepTaskRequest;
import com.ventourkids.management.operationplan.dto.OperationPrepTaskResponse;
import com.ventourkids.management.operationplan.dto.UpdatePrepTaskStatusRequest;
import com.ventourkids.management.operationplan.entity.OperationPrepTask;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskSource;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationPrepTaskRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Sửa trạng thái task KHÔNG bị chặn bởi BR-36 (khác nhóm/xe/HDV/checkpoint) — tick "đã xong" là
 * hoạt động thấp rủi ro, hợp lý ngay cả khi plan đã READY (vd xác nhận bữa ăn sát ngày đi).
 */
@Service
public class OperationPrepTaskServiceImpl implements OperationPrepTaskService {

    private final OperationPrepTaskRepository prepTaskRepository;
    private final OperationPlanRepository planRepository;

    public OperationPrepTaskServiceImpl(OperationPrepTaskRepository prepTaskRepository,
            OperationPlanRepository planRepository) {
        this.prepTaskRepository = prepTaskRepository;
        this.planRepository = planRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OperationPrepTaskResponse> findByPlan(UUID planId) {
        return prepTaskRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public OperationPrepTaskResponse create(UUID planId, CreatePrepTaskRequest req, UUID actorAccountId) {
        if (!planRepository.existsById(planId)) {
            throw new AppException("OPPLAN_NOT_FOUND", "Operation plan not found", HttpStatus.NOT_FOUND);
        }
        OperationPrepTask task = new OperationPrepTask();
        task.setOperationPlanId(planId);
        task.setTitle(req.getTitle().trim());
        task.setDescription(req.getDescription());
        task.setCategory(req.getCategory());
        task.setQuantity(req.getQuantity());
        task.setImportant(req.isImportant());
        task.setDueOffsetDays(req.getDueOffsetDays());
        task.setSource(OperationPrepTaskSource.MANUAL);
        return toResponse(prepTaskRepository.save(task));
    }

    @Override
    @Transactional
    public OperationPrepTaskResponse updateStatus(UUID planId, UUID taskId, UpdatePrepTaskStatusRequest req,
            UUID actorAccountId) {
        OperationPrepTask task = prepTaskRepository.findById(taskId)
                .orElseThrow(() -> new AppException("OPPLAN_PREP_TASK_NOT_FOUND",
                        "Prep task not found", HttpStatus.NOT_FOUND));
        if (!task.getOperationPlanId().equals(planId)) {
            throw new AppException("OPPLAN_PREP_TASK_NOT_FOUND",
                    "Prep task does not belong to this plan", HttpStatus.NOT_FOUND);
        }
        task.setStatus(req.getStatus());
        return toResponse(prepTaskRepository.save(task));
    }

    private OperationPrepTaskResponse toResponse(OperationPrepTask t) {
        return new OperationPrepTaskResponse(t.getId(), t.getTitle(), t.getDescription(), t.getCategory(),
                t.getQuantity(), t.getStatus(), t.getSource(), t.isImportant(), t.getDueOffsetDays());
    }
}
