package com.ventourkids.features.analytics.service;

import java.util.UUID;

/**
 * @param audience view mode
 * @param salesStaffProfileId when set, restrict bookings/contracts to this Sales Staff's portfolio
 */
public record AnalyticsScope(AnalyticsAudience audience, UUID salesStaffProfileId) {

    public static AnalyticsScope sales(UUID salesStaffProfileId) {
        return new AnalyticsScope(AnalyticsAudience.SALES, salesStaffProfileId);
    }

    public static AnalyticsScope tourManager() {
        return new AnalyticsScope(AnalyticsAudience.TOUR_MANAGER, null);
    }

    public boolean isSales() {
        return audience == AnalyticsAudience.SALES;
    }

    public boolean isTourManager() {
        return audience == AnalyticsAudience.TOUR_MANAGER;
    }
}
