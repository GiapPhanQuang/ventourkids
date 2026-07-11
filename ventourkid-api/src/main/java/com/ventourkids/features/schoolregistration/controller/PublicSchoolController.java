package com.ventourkids.features.schoolregistration.controller;

import com.ventourkids.features.schoolregistration.dto.PublicSchoolSearchResponse;
import com.ventourkids.features.schoolregistration.service.PublicSchoolSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth/schools")
@Tag(name = "Public Schools", description = "Public endpoints for selecting verified schools during registration")
public class PublicSchoolController {
    private final PublicSchoolSearchService schoolSearchService;

    public PublicSchoolController(PublicSchoolSearchService schoolSearchService) {
        this.schoolSearchService = schoolSearchService;
    }

    @GetMapping("/search")
    @Operation(summary = "Search active schools for school representative registration")
    public ResponseEntity<Page<PublicSchoolSearchResponse>> searchSchools(
            @RequestParam(required = false) String keyword,
            Pageable pageable) {
        return ResponseEntity.ok(schoolSearchService.search(keyword, pageable));
    }
}
