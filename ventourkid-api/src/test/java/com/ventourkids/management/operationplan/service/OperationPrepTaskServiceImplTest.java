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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-OPPLAN-TDD-002 §Nhóm D2 — CHỈ OPPLAN-TC-135 (operator thêm task MANUAL +
 * đổi status). OPPLAN-TC-134/136 (seed SEEDED từ booking_additional_items.ops_relevant) KHÔNG viết
 * được — cột {@code ops_relevant} chưa tồn tại trên BookingAdditionalItem dù ADR-BOOKING-service-
 * line-items-and-contract-modeling đã đặc tả (gap ghi nhận, xem memory project_resource_mgmt_docs).
 * seedPrepTasksIfEmpty() do đó CHƯA được implement — operator tạo mọi task bằng tay (MANUAL) cho
 * tới khi field đó có ở phía booking, khớp EDS-000 §9.3 "degrade graceful".
 *
 * <p>2026-07-21: prep task chuyển từ bảng riêng sang 1 phần tử trong
 * {@code operation_plans.prep_tasks} (jsonb) — test giờ mock {@link OperationPlanRepository} thay
 * vì repository riêng, và assert bằng cách đọc lại {@code plan.getPrepTasks()} sau khi service lưu.
 */
@ExtendWith(MockitoExtension.class)
class OperationPrepTaskServiceImplTest {

    @Mock
    private OperationPlanRepository planRepository;

    private OperationPrepTaskService service;

    @BeforeEach
    void setUp() {
        service = new OperationPrepTaskServiceImpl(planRepository);
    }

    private OperationPlan planWithId(UUID planId) {
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        return plan;
    }

    // OPPLAN-TC-135 — operator thêm task MANUAL.
    @Test
    void create_alwaysSetsSourceManual() {
        UUID planId = UUID.randomUUID();
        OperationPlan plan = planWithId(planId);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(planRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CreatePrepTaskRequest req = new CreatePrepTaskRequest();
        req.setTitle("Chuẩn bị 80 suất bữa phụ");
        req.setCategory(OperationPrepTaskCategory.MEAL);
        req.setQuantity(80);
        req.setImportant(true);

        OperationPrepTaskResponse res = service.create(planId, req, UUID.randomUUID());

        assertThat(res.source()).isEqualTo(OperationPrepTaskSource.MANUAL);
        assertThat(res.status()).isEqualTo(OperationPrepTaskStatus.TODO);
        assertThat(res.important()).isTrue();
        assertThat(res.quantity()).isEqualTo(80);
        assertThat(plan.getPrepTasks()).hasSize(1);
        assertThat(plan.getPrepTasks().get(0).getId()).isEqualTo(res.id());
    }

    @Test
    void create_whenPlanMissing_throwsNotFound() {
        UUID planId = UUID.randomUUID();
        when(planRepository.findById(planId)).thenReturn(Optional.empty());

        CreatePrepTaskRequest req = new CreatePrepTaskRequest();
        req.setTitle("x");

        assertThatThrownBy(() -> service.create(planId, req, UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_NOT_FOUND");
    }

    // OPPLAN-TC-135 — đổi TODO→DONE / NOT_APPLICABLE (vé "nếu có").
    @Test
    void updateStatus_todoToDone() {
        UUID planId = UUID.randomUUID();
        OperationPrepTaskItem task = new OperationPrepTaskItem();
        task.setId(UUID.randomUUID());
        task.setStatus(OperationPrepTaskStatus.TODO);
        OperationPlan plan = planWithId(planId);
        plan.setPrepTasks(new java.util.ArrayList<>(java.util.List.of(task)));
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(planRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdatePrepTaskStatusRequest req = new UpdatePrepTaskStatusRequest();
        req.setStatus(OperationPrepTaskStatus.DONE);
        OperationPrepTaskResponse res = service.updateStatus(planId, task.getId(), req, UUID.randomUUID());

        assertThat(res.status()).isEqualTo(OperationPrepTaskStatus.DONE);
    }

    @Test
    void updateStatus_notApplicableForOptionalTask() {
        UUID planId = UUID.randomUUID();
        OperationPrepTaskItem task = new OperationPrepTaskItem();
        task.setId(UUID.randomUUID());
        task.setStatus(OperationPrepTaskStatus.TODO);
        OperationPlan plan = planWithId(planId);
        plan.setPrepTasks(new java.util.ArrayList<>(java.util.List.of(task)));
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(planRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdatePrepTaskStatusRequest req = new UpdatePrepTaskStatusRequest();
        req.setStatus(OperationPrepTaskStatus.NOT_APPLICABLE);
        OperationPrepTaskResponse res = service.updateStatus(planId, task.getId(), req, UUID.randomUUID());

        assertThat(res.status()).isEqualTo(OperationPrepTaskStatus.NOT_APPLICABLE);
    }

    @Test
    void updateStatus_whenTaskBelongsToDifferentPlan_throwsNotFound() {
        UUID planId = UUID.randomUUID();
        OperationPrepTaskItem task = new OperationPrepTaskItem();
        task.setId(UUID.randomUUID());
        // plan tồn tại nhưng KHÔNG chứa task này trong prepTasks — mô phỏng taskId thuộc plan khác.
        OperationPlan plan = planWithId(planId);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));

        UpdatePrepTaskStatusRequest req = new UpdatePrepTaskStatusRequest();
        req.setStatus(OperationPrepTaskStatus.DONE);

        assertThatThrownBy(() -> service.updateStatus(planId, task.getId(), req, UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_PREP_TASK_NOT_FOUND");
    }
}
