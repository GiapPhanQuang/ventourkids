package com.ventourkids.features.booking.service;

/**
 * Events accepted by {@link BookingStateMachine}. Each event maps to exactly one
 * allowed (fromStatus, toStatus, requiredRoles) row in the transition table.
 * Contract upload/approve/reject are not booking events — they live on the Contract entity.
 */
public enum BookingTransitionEvent {
    SUBMIT,
    CLAIM,
    PROPOSAL_CREATED,
    PROPOSAL_ACCEPTED,
    PROPOSAL_REJECTED,
    PROPOSAL_EXPIRED,
    /** Sales finalizes signed contract (or TM confirms) → CONFIRMED. */
    TOUR_CONFIRMED,
    /** Đồng bộ từ OperationPlan READY→IN_PROGRESS (ADR-OPPLAN-state-machine-and-seed §D1). Actor SYSTEM. */
    TOUR_STARTED,
    /** Đồng bộ từ OperationPlan IN_PROGRESS→COMPLETED. Actor SYSTEM. */
    TOUR_COMPLETED,
    /** Hủy sớm (DRAFT / PENDING / IN_CONSULTATION) — School / Sales / TM. */
    CANCEL,
    /**
     * Hủy chuyến đã chốt (ACCEPTED / CONFIRMED) — chỉ Tour Manager / Admin,
     * kèm cascade plan CANCEL + ghi nhận hoàn tiền theo policy.
     */
    TOUR_CANCELLED
}
