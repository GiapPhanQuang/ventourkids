package com.ventourkids.features.tourclosing.entity;

/**
 * Checklist row status (not {@code operation_plans.status}).
 * Phase A uses {@link #IN_PROGRESS} and {@link #READY_TO_COMPLETE}; COMPLETED is reserved for Phase B.
 */
public enum TourClosingStatus {
    IN_PROGRESS,
    READY_TO_COMPLETE,
    COMPLETED,
    REJECTED
}
