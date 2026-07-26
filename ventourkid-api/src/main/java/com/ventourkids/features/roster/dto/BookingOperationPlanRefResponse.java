package com.ventourkids.features.roster.dto;

import java.util.UUID;

/**
 * Lightweight booking → operation plan reference for roster/invite UI.
 */
public record BookingOperationPlanRefResponse(UUID operationPlanId) {
}
