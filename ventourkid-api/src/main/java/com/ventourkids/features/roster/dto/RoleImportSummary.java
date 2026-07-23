package com.ventourkids.features.roster.dto;

/**
 * PII-free per-role counters for accompanying adults.
 */
public record RoleImportSummary(String participantRole, int adultCount) {
    public RoleImportSummary incrementAdultCount() {
        return new RoleImportSummary(participantRole, adultCount + 1);
    }
}
