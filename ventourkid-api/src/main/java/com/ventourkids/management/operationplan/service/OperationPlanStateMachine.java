package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.entity.OperationPlan;

import java.util.UUID;

/**
 * Single source of truth for every {@code OperationPlan.status} transition (EDS-002 §3, BR-118).
 * Mirrors {@code BookingStateMachine}'s table-driven + history-writing shape, with one deliberate
 * difference: WHO may trigger a given transition is <b>not</b> decided here. Booking's rules are
 * static (role membership alone); Operation Plan's rules also depend on whether the actor is the
 * plan's current {@code leadOperatorStaffProfileId} — a runtime value a static table can't express.
 * Callers (service layer) MUST authorize the actor themselves before calling {@link #transition};
 * this method only enforces structural (fromStatus, event) validity and writes history.
 */
public interface OperationPlanStateMachine {
    /**
     * @param plan   the plan to transition (mutated in place on success)
     * @param event  the transition event being requested
     * @param actorAccountId the acting account's id, recorded in AuditLog (domain=OPERATION_PLAN)
     * @param reason optional free-text reason (e.g. TM return note, cancel reason), nullable
     * @throws com.ventourkids.common.exception.AppException {@code OPPLAN_INVALID_STATUS_TRANSITION}
     *         if no rule matches (plan.status, event)
     */
    void transition(OperationPlan plan, OperationPlanTransitionEvent event, UUID actorAccountId, String reason);

    /**
     * Ghi 1 dòng history cho hành động KHÔNG đổi status (vd TM override lead — ADR-OPPLAN-operator-
     * self-claim §Decision 3) — from=to=status hiện tại, giữ dấu vết BR-118 mà không cần bảng audit riêng.
     */
    void recordLeadReassignment(OperationPlan plan, UUID actorAccountId, String reason);

    /**
     * Ghi 1 dòng history cho việc "chốt danh sách học sinh" (set {@code roster_locked_at}) — cũng
     * không đổi status, chỉ ghi dấu vết ai chốt khi nào (BR-118), tương tự recordLeadReassignment.
     */
    void recordRosterLock(OperationPlan plan, UUID actorAccountId, String reason);
}
