package com.ventourkids.features.search.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.search.dto.MediaSearchResponse;
import com.ventourkids.features.search.dto.StudentSearchReindexResponse;
import com.ventourkids.features.search.dto.StudentImageSearchResponse;
import com.ventourkids.features.search.dto.TourPackageSearchReindexResponse;
import com.ventourkids.features.search.service.StudentImageSearchService;
import com.ventourkids.features.search.service.TourPackageSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.UUID;

@Tag(name = "Search", description = "Protected Elasticsearch-backed student image and media search")
@RestController
@RequestMapping("/api/v1/search")
public class SearchController {
    private final StudentImageSearchService studentImageSearchService;
    private final TourPackageSearchService tourPackageSearchService;

    public SearchController(
            StudentImageSearchService studentImageSearchService,
            TourPackageSearchService tourPackageSearchService) {
        this.studentImageSearchService = studentImageSearchService;
        this.tourPackageSearchService = tourPackageSearchService;
    }

    @Operation(summary = "Search students and primary face images by name")
    @GetMapping("/students/images")
    public ApiResponse<StudentImageSearchResponse> searchStudents(
            @RequestParam String name,
            @RequestParam(required = false) UUID schoolId,
            @RequestParam(required = false) UUID classId,
            @RequestParam(required = false) UUID tourId,
            @RequestParam(required = false) Boolean enrolled,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(
                "Student image search completed",
                studentImageSearchService.searchStudents(name, schoolId, classId, tourId, enrolled, page, size));
    }

    @Operation(summary = "Reindex active students from PostgreSQL into Elasticsearch")
    @PostMapping("/students/images/reindex")
    public ApiResponse<StudentSearchReindexResponse> reindexStudents() {
        return ApiResponse.success(
                "Student Elasticsearch index refreshed",
                studentImageSearchService.reindexStudents());
    }

    @Operation(summary = "Reindex published tour packages from PostgreSQL into Elasticsearch")
    @PostMapping("/tour-packages/reindex")
    public ApiResponse<TourPackageSearchReindexResponse> reindexTourPackages() {
        return ApiResponse.success(
                "Tour package Elasticsearch index refreshed",
                tourPackageSearchService.reindexPublishedTourPackages());
    }

    @Operation(summary = "Search approved tour media by tagged student name")
    @GetMapping("/media")
    public ApiResponse<MediaSearchResponse> searchMedia(
            @RequestParam(required = false) String studentName,
            @RequestParam(required = false) UUID studentId,
            @RequestParam(required = false) UUID tourId,
            @RequestParam(required = false) UUID schoolId,
            @RequestParam(defaultValue = "true") Boolean approved,
            @RequestParam(required = false) BigDecimal matchThreshold,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(
                "Media search completed",
                studentImageSearchService.searchMedia(studentName, studentId, tourId, schoolId, approved, matchThreshold, page, size));
    }
}
