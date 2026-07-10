package com.ventourkids.management.operationplan.entity;

/**
 * Lifecycle for an OperationPlan stub. Only PENDING_PLANNING is set today (on booking confirm);
 * the remaining states are placeholders for the Tour Operations module to drive later (BR-31/BR-37).
 */
public enum OperationPlanStatus {
    PENDING_PLANNING,
    IN_REVIEW,
    APPROVED,
    LOCKED
}
