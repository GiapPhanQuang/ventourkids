package com.ventourkids.management.operationplan.dto;

/**
 * Non-blocking Progress Hub signal (face enrollment / parent consent status).
 * Does not affect {@link ReadyCheckResponse#ready()}.
 */
public record ReadySoftSignal(
        String code,
        String message,
        long remaining,
        Long total,
        String fixTab) {}
