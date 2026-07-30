package com.ventourkids.management.gpsdevice.entity;

/**
 * Trạng thái registry thiết bị GPS (ADR-RESOURCE-04).
 * IN_USE phản ánh khi device đang được gán vào chuyến đi (trackerState = ACTIVE/STALE/…).
 * Transition hợp lệ: AVAILABLE ↔ MAINTENANCE, AVAILABLE/MAINTENANCE → LOST/RETIRED.
 * IN_USE là trạng thái read-only — do assignment service set, không thể chuyển trực tiếp.
 */
public enum TrackerStatus {
    AVAILABLE,
    IN_USE,
    MAINTENANCE,
    LOST,
    RETIRED
}
