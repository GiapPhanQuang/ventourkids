package com.ventourkids.management.operationplan.dto;

import java.util.Comparator;
import java.util.List;

/** {@code ready=true} iff every hard gate passed (warnings / softSignals don't block). */
public record ReadyCheckResponse(
        boolean ready,
        List<ReadyGateResult> gates,
        List<String> warnings,
        ReadyGateResult nextAction,
        List<ReadySoftSignal> softSignals) {

    public static ReadyCheckResponse of(
            List<ReadyGateResult> gates,
            List<String> warnings,
            List<ReadySoftSignal> softSignals) {
        List<ReadyGateResult> safeGates = gates == null ? List.of() : List.copyOf(gates);
        List<String> safeWarnings = warnings == null ? List.of() : List.copyOf(warnings);
        List<ReadySoftSignal> safeSoft = softSignals == null ? List.of() : List.copyOf(softSignals);
        boolean ready = safeGates.stream().allMatch(ReadyGateResult::passed);
        ReadyGateResult next = safeGates.stream()
                .filter(g -> !g.passed())
                .min(Comparator.comparingInt(ReadyGateResult::priority))
                .orElse(null);
        return new ReadyCheckResponse(ready, safeGates, safeWarnings, next, safeSoft);
    }
}
