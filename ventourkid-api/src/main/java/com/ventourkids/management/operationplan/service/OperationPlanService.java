package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.entity.OperationPlan;

import java.util.UUID;

public interface OperationPlanService {
    /**
     * Idempotently creates the OperationPlan stub for a just-confirmed booking (BR-30).
     * No-op if one already exists for the booking.
     */
    OperationPlan ensureForConfirmedBooking(UUID bookingId, UUID bookingVersionId);
}
