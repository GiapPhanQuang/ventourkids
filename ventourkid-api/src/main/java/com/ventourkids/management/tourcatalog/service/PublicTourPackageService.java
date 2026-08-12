package com.ventourkids.management.tourcatalog.service;

import com.ventourkids.management.tourcatalog.dto.PublicTourPackageResponse;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Public (guest-facing, unauthenticated) tour package reads — a SEPARATE
 * contract from the staff service so internal fields/methods can never leak
 * through shared code paths (ADR-09, BR-04/BR-54/BR-69).
 */
public interface PublicTourPackageService {

    /** Optional filters — only PUBLISHED packages are ever returned. */
    default List<PublicTourPackageResponse> searchPublic(String targetGrade, Integer durationDays,
            String destinationName, String tag, BigDecimal minPrice, BigDecimal maxPrice, String keyword) {
        return searchPublic(targetGrade, durationDays, destinationName, tag, minPrice, maxPrice, keyword, false);
    }

    List<PublicTourPackageResponse> searchPublic(String targetGrade, Integer durationDays, String destinationName,
            String tag, BigDecimal minPrice, BigDecimal maxPrice, String keyword, boolean summary);

    /**
     * Throws PKG_TOURPACKAGE_NOT_FOUND (404) for BOTH a missing id and a
     * non-PUBLISHED package — identical error, no existence leak (EDS-001 §9.3).
     */
    PublicTourPackageResponse findPublicById(UUID id);

    /** Count packages visible on the public catalog (PUBLISHED only). */
    long countPublished();
}
