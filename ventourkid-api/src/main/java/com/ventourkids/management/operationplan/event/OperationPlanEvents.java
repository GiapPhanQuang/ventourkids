package com.ventourkids.management.operationplan.event;

import java.time.Instant;
import java.util.UUID;

/** Domain events cho Operation Plan core (EDS-000 §6). */
public final class OperationPlanEvents {
    private OperationPlanEvents() {
    }

    public record Claimed(UUID operationPlanId, UUID operatorProfileId, UUID actorAccountId, Instant occurredAt) {
    }

    public record Ready(UUID operationPlanId, UUID actorAccountId, Instant occurredAt) {
    }

    public record Started(UUID operationPlanId, UUID actorAccountId, Instant occurredAt) {
    }

    public record Completed(UUID operationPlanId, UUID actorAccountId, Instant occurredAt) {
    }

    /** Ops imported roster and school still needs to confirm headcount (ONLINE). */
    public record RosterConfirmRequested(
            UUID operationPlanId, UUID bookingId, UUID actorAccountId, Instant occurredAt) {
    }

    /** School representative confirmed roster headcount online. */
    public record RosterConfirmedBySchool(
            UUID operationPlanId, UUID bookingId, UUID actorAccountId, Instant occurredAt) {
    }

    /** Operator submitted plan for Tour Manager review. */
    public record SubmittedForReview(UUID operationPlanId, UUID actorAccountId, Instant occurredAt) {
    }

    /** Tour Manager approved or returned a plan under review. */
    public record ReviewDecided(
            UUID operationPlanId, UUID actorAccountId, boolean approved, String note, Instant occurredAt) {
    }
}
