package com.ventourkids.management.tourcatalog.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.tourcatalog.dto.PublicTourPackageResponse;
import com.ventourkids.management.tourcatalog.service.PublicTourPackageService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * PUBLIC tour package browsing for guests — UC-PUB-02/03/04.
 *
 * <p>Deliberately has NO {@code @PreAuthorize} anywhere: BR-69 requires
 * public-facing content to work without authentication. The matching
 * {@code permitAll()} whitelist for {@code GET /api/v1/public/**} lives in
 * SecurityConfig. Only PUBLISHED packages are reachable — the invariant is in
 * the repository layer (BR-04, BR-54; ADR-09).</p>
 */
@RestController
@RequestMapping("/api/v1/public/tour-packages")
public class PublicTourPackageController {

    private final PublicTourPackageService publicTourPackageService;

    public PublicTourPackageController(PublicTourPackageService publicTourPackageService) {
        this.publicTourPackageService = publicTourPackageService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<PublicTourPackageResponse>>> search(
            @RequestParam(required = false) String targetGrade,
            @RequestParam(required = false) Integer durationDays,
            @RequestParam(required = false) String destinationName,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean summary) {
        List<PublicTourPackageResponse> response = publicTourPackageService.searchPublic(
                targetGrade, durationDays, destinationName, tag, minPrice, maxPrice, keyword, summary);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Tour packages retrieved successfully", response));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<PublicTourPackageResponse>> findById(@PathVariable UUID id) {
        PublicTourPackageResponse response = publicTourPackageService.findPublicById(id);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Tour package retrieved successfully", response));
    }
}
