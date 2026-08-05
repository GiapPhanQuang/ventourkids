package com.ventourkids.features.analytics.service;

/** Who is consuming analytics — drives data filter and which series are returned. */
public enum AnalyticsAudience {
    SALES,
    TOUR_MANAGER;

    public static AnalyticsAudience fromParam(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return switch (raw.trim().toLowerCase().replace('-', '_')) {
            case "sales" -> SALES;
            case "tour_manager", "tourmanager", "tm" -> TOUR_MANAGER;
            default -> throw new IllegalArgumentException("Unknown analytics audience: " + raw);
        };
    }
}
