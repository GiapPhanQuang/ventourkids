package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.Booking;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Single source of truth for every {@code Booking.status} transition — ADR-03.
 * No service/controller may set {@code Booking.status} directly; every change
 * must go through {@link #transition}, which validates the transition against
 * the table in ADR-03 §4, checks the actor's role, mutates the booking, and
 * writes a {@code BookingStatusHistory} row (BR-118) in the same transaction.
 */
public interface BookingStateMachine {
    /**
     * @param booking     the booking to transition (mutated in place on success)
     * @param event       the transition event being requested
     * @param actorRoles  the acting account's role names (e.g. "SALES_STAFF")
     * @param actorAccountId the acting account's id, recorded in BookingStatusHistory
     * @param reason      optional free-text reason (e.g. rejection reason), nullable
     * @throws com.ventourkids.common.exception.AppException
     *         {@code BKG_INVALID_STATUS_TRANSITION} if no rule matches (booking.status, event);
     *         {@code BKG_ACCESS_DENIED} if the rule exists but actorRoles doesn't contain an allowed role
     */
    void transition(Booking booking, BookingTransitionEvent event, Set<String> actorRoles, UUID actorAccountId, String reason);

    default void transition(Booking booking, BookingTransitionEvent event, Set<String> actorRoles,
            UUID actorAccountId, String reason, Map<String, Object> auditPayload) {
        transition(booking, event, actorRoles, actorAccountId, reason);
    }
}
