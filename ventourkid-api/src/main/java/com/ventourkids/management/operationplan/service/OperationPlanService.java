package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.dto.AssignLeadRequest;
import com.ventourkids.management.operationplan.dto.OperationCheckpointResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanDetailResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanSummaryResponse;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.dto.ReviewDecisionRequest;
import com.ventourkids.management.operationplan.dto.UpdateCheckpointRequest;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;

import java.util.List;
import java.util.UUID;

public interface OperationPlanService {
    /**
     * Idempotently creates the OperationPlan stub for a just-confirmed booking (BR-30) and
     * seeds its checkpoints/vehicles from the accepted booking version
     * (ADR-OPPLAN-state-machine-and-seed §D2). No-op parts are skipped: existing plan is reused,
     * checkpoints/vehicles are only seeded when none exist yet.
     */
    OperationPlan ensureForConfirmedBooking(UUID bookingId, UUID bookingVersionId);

    /** Plan detail + checkpoints/vehicles/groups/prepTasks (mapped from booking itinerary) by plan id. */
    OperationPlanDetailResponse getDetail(UUID planId);

    /** Plan detail by booking id (tiện cho màn từ booking). */
    OperationPlanDetailResponse getDetailByBooking(UUID bookingId);

    /** Hàng đợi self-claim (unassignedOnly) hoặc "của tôi" (mineOperatorProfileId) — EDS-002 §5. */
    List<OperationPlanSummaryResponse> findQueue(OperationPlanStatus status, boolean unassignedOnly,
            UUID mineOperatorProfileId);

    /** Operator self-claim (ADR-OPPLAN-operator-self-claim §Decision 2). */
    OperationPlanDetailResponse claim(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId);

    /** TM override lead (ADR-OPPLAN-operator-self-claim §Decision 3) — không đổi status. */
    OperationPlanDetailResponse assignLead(UUID planId, AssignLeadRequest req, UUID tmAccountId);

    /** PLANNING → IN_REVIEW. Chỉ lead của plan hoặc TM/Admin. */
    OperationPlanDetailResponse submitForReview(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin);

    /** IN_REVIEW → APPROVED (approve=true) hoặc → PLANNING (approve=false, BR-37). */
    OperationPlanDetailResponse review(UUID planId, ReviewDecisionRequest req, UUID tmAccountId);

    /** APPROVED → READY — chạy READY validator (EDS-002 §6); fail → OPPLAN_READY_PRECONDITION_FAILED. */
    OperationPlanDetailResponse lockToReady(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin);

    /** Danh sách gate thiếu — không đổi status (dùng để hiển thị checklist trước khi lock). */
    ReadyCheckResponse checkReady(UUID planId);

    /** Tinh chỉnh checkpoint đã seed — thêm toạ độ (G-COORD)/sửa giờ. Chặn bởi BR-36 khi đã khoá. */
    OperationCheckpointResponse updateCheckpoint(UUID planId, UUID checkpointId, UpdateCheckpointRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin);
}
