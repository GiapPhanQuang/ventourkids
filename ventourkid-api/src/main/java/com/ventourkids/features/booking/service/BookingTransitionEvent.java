package com.ventourkids.features.booking.service;

/**
 * Events accepted by {@link BookingStateMachine}. Each event maps to exactly one
 * allowed (fromStatus, toStatus, requiredRoles) row in the transition table
 * defined by ADR-03 §4.
 */
public enum BookingTransitionEvent {
    SUBMIT,
    CLAIM,
    PROPOSAL_CREATED,
    PROPOSAL_ACCEPTED,
    PROPOSAL_REJECTED,
    PROPOSAL_EXPIRED,
    CONTRACT_UPLOADED,
    CONTRACT_APPROVED,
    CONTRACT_REJECTED,
    TOUR_CONFIRMED,
    /** Đồng bộ từ OperationPlan READY→IN_PROGRESS (ADR-OPPLAN-state-machine-and-seed §D1). Actor SYSTEM. */
    TOUR_STARTED,
    /** Đồng bộ từ OperationPlan IN_PROGRESS→COMPLETED. Actor SYSTEM. */
    TOUR_COMPLETED,
    CANCEL
}
