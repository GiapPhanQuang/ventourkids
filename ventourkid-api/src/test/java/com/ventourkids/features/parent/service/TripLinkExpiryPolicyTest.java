package com.ventourkids.features.parent.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class TripLinkExpiryPolicyTest {

    private final TripLinkExpiryPolicy policy = new TripLinkExpiryPolicy();
    private final Instant createdAt = Instant.parse("2026-08-14T10:00:00Z");

    @Test
    void keepsAtLeastSevenDaysForPastTour() {
        assertThat(policy.expiresAt(LocalDate.of(2026, 8, 13), createdAt))
                .isEqualTo(Instant.parse("2026-08-21T10:00:00Z"));
    }

    @Test
    void keepsAtLeastSevenDaysForTourToday() {
        assertThat(policy.expiresAt(LocalDate.of(2026, 8, 14), createdAt))
                .isEqualTo(Instant.parse("2026-08-21T10:00:00Z"));
    }

    @Test
    void keepsAccessUntilSevenDaysAfterFutureTourInVietnamTime() {
        assertThat(policy.expiresAt(LocalDate.of(2026, 9, 1), createdAt))
                .isEqualTo(Instant.parse("2026-09-07T17:00:00Z"));
    }
}
