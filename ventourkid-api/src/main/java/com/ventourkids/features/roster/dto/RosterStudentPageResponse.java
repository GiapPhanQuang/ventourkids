package com.ventourkids.features.roster.dto;

import java.util.List;

/**
 * Paginated internal roster list. PII is decrypted for authenticated roster viewers.
 */
public record RosterStudentPageResponse(
        List<RosterStudentResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        /** Distinct class names for filter dropdown (status-scoped, not query-scoped). */
        List<String> classNames,
        /** Active student count for summary badges (ignores class/query filters). */
        long totalActive,
        /**
         * Active students with a primary ACTIVE face embedding (plan-scoped, ignores list filters).
         */
        long faceEnrolledCount) {
}
