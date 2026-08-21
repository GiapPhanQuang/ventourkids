package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.operationplan.dto.CreatePrepTaskRequest;
import com.ventourkids.management.operationplan.dto.OperationPrepTaskResponse;
import com.ventourkids.management.operationplan.dto.UpdatePrepTaskStatusRequest;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskCategory;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskItem;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskSource;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Prep task giờ là 1 phần tử trong {@code operation_plans.prep_tasks} (jsonb), không phải bảng
 * riêng (2026-07-21 — gộp bảng theo hướng refactor chung: 1 operator/plan, khối lượng nhỏ, chỉ
 * sống trong giai đoạn chuẩn bị, không cần join/filter cấp DB). Mọi thao tác load nguyên
 * {@link OperationPlan}, sửa list trong bộ nhớ, rồi lưu lại cả plan.
 *
 * <p>Sửa trạng thái task KHÔNG bị chặn bởi BR-36 (khác nhóm/xe/HDV/checkpoint) — tick "đã xong" là
 * hoạt động thấp rủi ro, hợp lý ngay cả khi plan đã READY (vd xác nhận bữa ăn sát ngày đi).
 */
@Service
public class OperationPrepTaskServiceImpl implements OperationPrepTaskService {

    private final OperationPlanRepository planRepository;

    public OperationPrepTaskServiceImpl(OperationPlanRepository planRepository) {
        this.planRepository = planRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OperationPrepTaskResponse> findByPlan(UUID planId) {
        return getPlanOrThrow(planId).getPrepTasks().stream()
                .sorted(Comparator.comparing(OperationPrepTaskItem::getCreatedAt))
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public OperationPrepTaskResponse create(UUID planId, CreatePrepTaskRequest req, UUID actorAccountId) {
        OperationPlan plan = getPlanOrThrow(planId);

        OperationPrepTaskItem task = new OperationPrepTaskItem();
        task.setId(UUID.randomUUID());
        task.setTitle(req.getTitle().trim());
        task.setDescription(req.getDescription());
        task.setCategory(req.getCategory());
        task.setQuantity(req.getQuantity());
        task.setImportant(req.isImportant());
        task.setDueOffsetDays(req.getDueOffsetDays());
        task.setSource(OperationPrepTaskSource.MANUAL);
        task.setStatus(OperationPrepTaskStatus.TODO);
        Instant now = Instant.now();
        task.setCreatedAt(now);
        task.setUpdatedAt(now);

        plan.getPrepTasks().add(task);
        planRepository.save(plan);
        return toResponse(task);
    }

    @Override
    @Transactional
    public OperationPrepTaskResponse updateStatus(UUID planId, UUID taskId, UpdatePrepTaskStatusRequest req,
            UUID actorAccountId) {
        OperationPlan plan = getPlanOrThrow(planId);
        OperationPrepTaskItem task = plan.getPrepTasks().stream()
                .filter(t -> taskId.equals(t.getId()))
                .findFirst()
                .orElseThrow(() -> new AppException("OPPLAN_PREP_TASK_NOT_FOUND",
                        "Prep task not found", HttpStatus.NOT_FOUND));

        task.setStatus(req.getStatus());
        task.setNote(req.getNote() == null ? null : req.getNote().trim());
        task.setUpdatedAt(Instant.now());
        planRepository.save(plan);
        return toResponse(task);
    }

    @Override
    @Transactional
    public int seedDefaultPrepTasksIfEmpty(UUID planId) {
        OperationPlan plan = getPlanOrThrow(planId);
        if (plan.getPrepTasks() != null && !plan.getPrepTasks().isEmpty()) {
            return 0;
        }
        Instant now = Instant.now();
        List<OperationPrepTaskItem> seeded = List.of(
                seededTask("Xác nhận sĩ số và chốt danh sách", "Đối chiếu hợp đồng, import roster, xác nhận BR-55 và lock roster.",
                        OperationPrepTaskCategory.STAFF, true, now),
                seededTask("Phân xe và kiểm tra sức chứa", "Xếp học sinh/người đi kèm đủ chỗ trên từng xe.",
                        OperationPrepTaskCategory.STAFF, true, now),
                seededTask("Xác nhận HDV bật GPS điện thoại", "Mỗi xe có học sinh phải có HDV với GPS điện thoại trước READY.",
                        OperationPrepTaskCategory.OTHER, true, now),
                seededTask("Xếp hướng dẫn viên lên từng xe", "Mỗi xe đang chở học sinh phải có HDV ACTIVE.",
                        OperationPrepTaskCategory.STAFF, true, now),
                seededTask("Rà soát lịch trình và toạ độ", "Bổ sung toạ độ checkpoint; xác nhận dị ứng nếu có bữa MEAL.",
                        OperationPrepTaskCategory.EXPERIENCE, true, now),
                seededTask("Theo dõi đồng thuận khuôn mặt", "Theo dõi PH phản hồi qua link; hết hạn chưa trả lời thì hệ thống tự từ chối khuôn mặt.",
                        OperationPrepTaskCategory.MEDIA, false, now),
                seededTask("Hoàn tất đăng ký khuôn mặt còn thiếu",
                        "Sau khi PH đã đồng thuận: nhắc PH hoặc GV trên xe hỗ trợ enroll HS còn thiếu dữ liệu khuôn mặt (không chặn READY).",
                        OperationPrepTaskCategory.MEDIA, false, now));
        plan.getPrepTasks().addAll(seeded);
        planRepository.save(plan);
        return seeded.size();
    }

    private OperationPrepTaskItem seededTask(
            String title, String description, OperationPrepTaskCategory category, boolean important, Instant now) {
        OperationPrepTaskItem task = new OperationPrepTaskItem();
        task.setId(UUID.randomUUID());
        task.setTitle(title);
        task.setDescription(description);
        task.setCategory(category);
        task.setImportant(important);
        task.setSource(OperationPrepTaskSource.SEEDED);
        task.setStatus(OperationPrepTaskStatus.TODO);
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        return task;
    }

    private OperationPlan getPlanOrThrow(UUID planId) {
        return planRepository.findById(planId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND", "Operation plan not found",
                        HttpStatus.NOT_FOUND));
    }

    private OperationPrepTaskResponse toResponse(OperationPrepTaskItem t) {
        return new OperationPrepTaskResponse(t.getId(), t.getTitle(), t.getDescription(), t.getNote(),
                t.getCategory(), t.getQuantity(), t.getStatus(), t.getSource(), t.isImportant(), t.getDueOffsetDays());
    }
}
