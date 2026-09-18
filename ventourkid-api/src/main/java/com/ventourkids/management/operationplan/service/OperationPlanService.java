package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.dto.AssignLeadRequest;
import com.ventourkids.management.operationplan.dto.CreateCheckpointRequest;
import com.ventourkids.management.operationplan.dto.CreatePlanItemRequest;
import com.ventourkids.management.operationplan.dto.LockRosterRequest;
import com.ventourkids.management.operationplan.dto.OperationCheckpointResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanDetailResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanItemResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanSummaryResponse;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.dto.ReviewDecisionRequest;
import com.ventourkids.management.operationplan.dto.UpdateCheckpointRequest;
import com.ventourkids.management.operationplan.dto.UpdatePlanItemRequest;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface OperationPlanService {
    /**
     * Idempotently creates the OperationPlan stub for a confirmed booking (BR-30) and
     * seeds its checkpoints/vehicles from the accepted booking version
     * (ADR-OPPLAN-state-machine-and-seed §D2). Call only after booking is CONFIRMED
     * (e.g. contract finalize) or from roster import on a CONFIRMED booking — not on
     * proposal accept (ACCEPTED). No-op parts are skipped: existing plan is reused,
     * checkpoints/vehicles are only seeded when none exist yet.
     */
    OperationPlan ensureForConfirmedBooking(UUID bookingId, UUID bookingVersionId);

    /** Plan detail + checkpoints/vehicles/groups/prepTasks (mapped from booking itinerary) by plan id. */
    OperationPlanDetailResponse getDetail(UUID planId);

    /**
     * Plan detail by booking id (school / ops từ booking).
     * Actors without OPERATIONPLAN_* must pass the same school scope as roster ({@code ROSTER_VIEW}).
     */
    OperationPlanDetailResponse getDetailByBooking(UUID bookingId, UUID actorAccountId, Set<String> authorities);

    /**
     * Document/nested reads by plan id (e.g. insurance). Same school scope as
     * {@link #getDetailByBooking} when the actor lacks OPERATIONPLAN_*.
     */
    void assertCanViewPlanDocuments(UUID planId, UUID actorAccountId, Set<String> authorities);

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

    /**
     * Chốt danh sách học sinh — set {@code roster_locked_at} (gate G11-roster). Không đổi status,
     * không phải qua state machine transition. Sau khi chốt, trường/operator hết quyền re-import
     * (chặn ở {@code RosterImportService}). Fail nếu đã chốt rồi hoặc roster đang rỗng.
     * OFFLINE / School Rep chưa có account: bắt buộc attestation điện thoại trong {@code req}.
     * ONLINE: yêu cầu {@code school_roster_confirmed_at} đã có (School Rep confirm trước).
     */
    OperationPlanDetailResponse lockRoster(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin, LockRosterRequest req);

    /**
     * BR-55 — School Rep (ONLINE) xác nhận sĩ số cuối. Không khoá import ({@code roster_locked_at}).
     * Yêu cầu đã có ít nhất một học sinh ACTIVE trên roster của kế hoạch.
     */
    OperationPlanDetailResponse confirmRoster(UUID planId, UUID schoolRepProfileId, UUID actorAccountId);

    /**
     * READY → IN_PROGRESS thủ công (businessflow.md §8.2, Q21) — dự phòng cho trường hợp bất thường
     * khi trigger tự động (mở AttendanceSession đầu tiên tại checkpoint PICKUP) không áp dụng được.
     * Không có guard theo ngày — actor (lead operator/TM/Admin) tự chịu trách nhiệm khi dùng lối này.
     */
    OperationPlanDetailResponse startManually(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin, String reason);

    /**
     * IN_PROGRESS → COMPLETED thủ công — đồng bộ booking TOUR_COMPLETED qua state machine.
     * Chỉ lead operator hoặc TM/Admin.
     */
    OperationPlanDetailResponse completeManually(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin, String reason, boolean overrideRequiredItems);

    /**
     * Hủy plan (PENDING_PLANNING … READY → CANCELLED). Chỉ Tour Manager / Admin.
     * Không cho hủy khi IN_PROGRESS hoặc COMPLETED — gọi từ TourCancellationService.
     */
    OperationPlanDetailResponse cancel(UUID planId, UUID actorAccountId, boolean actorIsManagerOrAdmin, String reason);

    /**
     * Complete từ WF5 closing khi hard gates đã OK — bỏ qua kiểm tra lead/manager
     * (Guide cũng có thể kích hoạt khi checklist xanh hết). Attendance bắt buộc còn thiếu
     * được ghi nhận trong reason (override hệ thống).
     */
    OperationPlanDetailResponse completeFromClosingChecklist(UUID planId, UUID actorAccountId, String reason);

    /** Danh sách gate thiếu — không đổi status (dùng để hiển thị checklist trước khi lock). */
    ReadyCheckResponse checkReady(UUID planId);

    /** Tinh chỉnh checkpoint đã seed — thêm toạ độ (G-COORD)/sửa giờ. Chặn bởi BR-36 khi đã khoá. */
    OperationCheckpointResponse updateCheckpoint(UUID planId, UUID checkpointId, UpdateCheckpointRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin);

    /**
     * Thêm CONTENT checkpoint (activity catalog) vào điểm đến đã có trên plan.
     * Không tạo destination mới; không cho PICKUP/DROPOFF.
     */
    OperationCheckpointResponse createCheckpoint(UUID planId, CreateCheckpointRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin);

    /**
     * Xoá CONTENT checkpoint. Cấm PICKUP/DROPOFF và CONTENT cuối cùng trong destination.
     */
    void deleteCheckpoint(UUID planId, UUID checkpointId, UUID actorAccountId, boolean actorIsManagerOrAdmin);

    OperationPlanItemResponse createPlanItem(UUID planId, CreatePlanItemRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin);

    OperationPlanItemResponse updatePlanItem(UUID planId, UUID itemId, UpdatePlanItemRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin);

    void deletePlanItem(UUID planId, UUID itemId, UUID actorAccountId, boolean actorIsManagerOrAdmin);
}
