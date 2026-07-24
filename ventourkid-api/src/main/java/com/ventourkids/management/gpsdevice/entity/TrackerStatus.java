package com.ventourkids.management.gpsdevice.entity;

/** Trạng thái registry thiết bị GPS (ADR-RESOURCE-04). IN_USE không ở đây — suy từ assignment. */
public enum TrackerStatus {
    AVAILABLE,
    MAINTENANCE,
    LOST,
    RETIRED
}
