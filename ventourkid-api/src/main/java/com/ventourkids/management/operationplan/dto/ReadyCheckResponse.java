package com.ventourkids.management.operationplan.dto;

import java.util.List;

/** {@code ready=true} iff every hard gate passed (warnings don't block — see ReadyGateResult per-gate). */
public record ReadyCheckResponse(boolean ready, List<ReadyGateResult> gates, List<String> warnings) {
}
