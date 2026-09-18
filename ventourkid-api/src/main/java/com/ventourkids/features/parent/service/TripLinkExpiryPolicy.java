package com.ventourkids.features.parent.service;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Shared expiry policy for parent links that grant access to one trip. */
@Component
public class TripLinkExpiryPolicy {

    public static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Duration MINIMUM_ACCESS = Duration.ofDays(7);

    public Instant expiresAt(LocalDate tourDate) {
        return expiresAt(tourDate, Instant.now());
    }

    public Instant expiresAt(LocalDate tourDate, Instant createdAt) {
        Instant minimumExpiry = createdAt.plus(MINIMUM_ACCESS);
        if (tourDate == null) {
            return minimumExpiry;
        }
        Instant tourExpiry = tourDate.plusDays(7).atStartOfDay(VIETNAM_ZONE).toInstant();
        return tourExpiry.isAfter(minimumExpiry) ? tourExpiry : minimumExpiry;
    }
}
