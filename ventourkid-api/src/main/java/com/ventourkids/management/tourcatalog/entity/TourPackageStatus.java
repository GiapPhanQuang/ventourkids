package com.ventourkids.management.tourcatalog.entity;

/**
 * Tour package publish lifecycle (ADR-09, BR-04/BR-54). ARCHIVED is terminal —
 * no transition leaves it.
 */
public enum TourPackageStatus {
    DRAFT,
    PUBLISHED,
    ARCHIVED,
    DEACTIVATED
}
