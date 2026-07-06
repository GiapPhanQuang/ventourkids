package com.ventourkids.management.activity.entity;

/**
 * Lifecycle status of a catalog activity. Inferred field (Confidence: Trung
 * bình) — not present in the ERD; adopted from the Destination soft-delete
 * principle, no direct BR (ADR-08 §Rationale).
 */
public enum ActivityStatus {
    ACTIVE,
    INACTIVE
}
