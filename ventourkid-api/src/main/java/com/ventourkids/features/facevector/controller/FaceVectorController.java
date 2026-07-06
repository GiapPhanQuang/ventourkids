package com.ventourkids.features.facevector.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureRequest;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureResponse;
import com.ventourkids.features.facevector.dto.FaceEnrollmentRequest;
import com.ventourkids.features.facevector.dto.FaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceSearchRequest;
import com.ventourkids.features.facevector.dto.FaceSearchResult;
import com.ventourkids.features.facevector.dto.FaceStatusResponse;
import com.ventourkids.features.facevector.service.FaceVectorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Face Vector", description = "Face enrollment, vector search, and face-assisted attendance")
@RestController
@RequestMapping("/api/v1/face")
public class FaceVectorController {
    private final FaceVectorService faceVectorService;

    public FaceVectorController(FaceVectorService faceVectorService) {
        this.faceVectorService = faceVectorService;
    }

    @Operation(summary = "Get a student's face profile and enrollment status")
    @GetMapping("/students/{studentId}/status")
    public ApiResponse<FaceStatusResponse> getStatus(@PathVariable UUID studentId) {
        return ApiResponse.success("Face status retrieved", faceVectorService.getStatus(studentId));
    }

    @Operation(summary = "Register an accepted face sample and optional embedding")
    @PostMapping("/enrollments")
    public ApiResponse<FaceEnrollmentResponse> enroll(
            @Valid @RequestBody FaceEnrollmentRequest request,
            Authentication authentication) {
        return ApiResponse.success("Face enrollment saved", faceVectorService.enroll(actorId(authentication), request));
    }

    @Operation(summary = "Search nearest enrolled student faces by embedding")
    @PostMapping("/search")
    public ApiResponse<List<FaceSearchResult>> search(@Valid @RequestBody FaceSearchRequest request) {
        return ApiResponse.success("Face candidates retrieved", faceVectorService.search(request));
    }

    @Operation(summary = "Capture face-assisted attendance and write match log")
    @PostMapping("/attendance/captures")
    public ApiResponse<FaceAttendanceCaptureResponse> captureAttendance(
            @Valid @RequestBody FaceAttendanceCaptureRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Face attendance capture processed",
                faceVectorService.captureAttendance(actorId(authentication), request));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
