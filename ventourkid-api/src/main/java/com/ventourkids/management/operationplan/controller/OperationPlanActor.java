package com.ventourkids.management.operationplan.controller;

import java.util.Set;
import java.util.UUID;

/**
 * Resolved identity context for the current request — mirrors {@code BookingActor}.
 * {@code operatorProfileId} is null unless the account has role TOUR_OPERATOR_STAFF (TM/ADMIN have
 * no operator profile — they act via {@link #isManagerOrAdmin()}, not lead-of-plan comparison).
 */
public record OperationPlanActor(UUID accountId, Set<String> roles, UUID operatorProfileId) {

    public boolean isOperator() {
        return roles.contains("TOUR_OPERATOR_STAFF");
    }

    public boolean isManagerOrAdmin() {
        return roles.contains("TOUR_MANAGER") || roles.contains("ADMIN");
    }
}
