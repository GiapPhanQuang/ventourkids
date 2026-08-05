package com.ventourkids.features.aiassistant.tool;

import java.util.regex.Pattern;

/**
 * Shared intent helpers so search/detail tools do not steal each other's questions.
 */
final class TourQuestionIntents {
    /**
     * "tour Lang co Duong Lam là tour nào", "tour STEM là gì", "giới thiệu tour Ba Vì".
     */
    static final Pattern NAMED_TOUR_IDENTITY = Pattern.compile(
            "tour\\s+.{2,120}?\\s+(la\\s+)?(tour\\s+)?nao\\b"
                    + "|tour\\s+.{2,120}?\\s+la\\s+gi\\b"
                    + "|gioi\\s+thieu(\\s+ve)?\\s+tour\\s+.{2,120}"
                    + "|(day\\s+la|cho\\s+toi\\s+biet)\\s+tour\\s+.{2,120}",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private TourQuestionIntents() {
    }

    static boolean isNamedTourIdentityQuestion(String normalized) {
        return normalized != null && !normalized.isBlank() && NAMED_TOUR_IDENTITY.matcher(normalized).find();
    }
}
