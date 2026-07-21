package com.ventourkids.management.operationplan.dto;

/** One gate's outcome (EDS-002 §6). {@code code} matches the gate ids in the table (e.g. G11-roster). */
public record ReadyGateResult(String code, boolean passed, String message) {
}
