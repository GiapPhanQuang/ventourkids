package com.ventourkids.features.analytics.dto;

import java.util.List;
import java.util.UUID;

public record FeedbackAnalyticsResponse(
        Double averageRating,
        long ratingCount,
        List<RatingBucket> ratingDistribution,
        List<FeedbackItem> recent) {

    public record RatingBucket(int rating, long count) {
    }

    public record FeedbackItem(
            UUID operationPlanId,
            UUID tourPackageId,
            String packageName,
            String actorRole,
            int rating,
            String comment,
            String submittedAt) {
    }
}
