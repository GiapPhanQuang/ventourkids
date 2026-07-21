package com.ventourkids.management.operationplan.entity;

/**
 * Full lifecycle (ADR-OPPLAN-state-machine-and-seed §D1, businessflow §3.4). Replaces the old
 * 4-value stub (PENDING_PLANNING/IN_REVIEW/APPROVED/LOCKED) — LOCKED is renamed READY (V44 migrates
 * existing LOCKED rows). Every transition MUST go through {@link com.ventourkids.management.operationplan.service.OperationPlanStateMachine}.
 */
public enum OperationPlanStatus {
    PENDING_PLANNING,
    PLANNING,
    IN_REVIEW,
    APPROVED,
    READY,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED
}
