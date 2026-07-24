package com.ventourkids.management.tourguide.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events cho Tour Guide registry (EDS-000 §5). Subscriber audit-log dùng chung xử lý sau;
 * hiện chỉ cần publish đúng payload.
 */
public final class TourGuideEvents {
    private TourGuideEvents() {
    }

    public record Registered(UUID guideProfileId, UUID accountId, String guideCode,
                             UUID actorAccountId, Instant occurredAt) {
    }

    public record StatusChanged(UUID guideProfileId, String fromStatus, String toStatus,
                                UUID actorAccountId, Instant occurredAt) {
    }
}
