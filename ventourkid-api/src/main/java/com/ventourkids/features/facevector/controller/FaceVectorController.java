package com.ventourkids.features.facevector.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureRequest;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureResponse;
import com.ventourkids.features.facevector.dto.FaceEnrollmentRequest;
import com.ventourkids.features.facevector.dto.FaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceImageUploadResponse;
import com.ventourkids.features.facevector.dto.MultiAngleFaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceSearchRequest;
import com.ventourkids.features.facevector.dto.FaceSearchResult;
import com.ventourkids.features.facevector.dto.FaceStatusResponse;
import com.ventourkids.features.facevector.service.FaceVectorService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Tag(name = "Face Vector", description = "Face enrollment, vector search, and face-assisted attendance")
@RestController
@RequestMapping("/api/v1/face")
public class FaceVectorController {
    private final FaceVectorService faceVectorService;
    private final ObjectMapper objectMapper;

    public FaceVectorController(FaceVectorService faceVectorService, ObjectMapper objectMapper) {
        this.faceVectorService = faceVectorService;
        this.objectMapper = objectMapper;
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

    @Operation(summary = "Upload a face enrollment image and return the stored image URL")
    @PostMapping(value = "/enrollments/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<FaceImageUploadResponse> uploadEnrollmentImage(
            @RequestParam UUID studentId,
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.success("Face enrollment image uploaded", faceVectorService.uploadEnrollmentImage(studentId, file));
    }

    @Operation(summary = "Upload a face image and register an accepted face sample")
    @PostMapping(value = "/enrollments/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<FaceEnrollmentResponse> enrollWithImage(
            @RequestParam UUID studentId,
            @RequestParam UUID schoolId,
            @RequestParam(required = false) UUID consentRecordId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String pose,
            @RequestParam(required = false) BigDecimal qualityScore,
            @RequestParam(required = false) BigDecimal blurScore,
            @RequestParam(required = false) BigDecimal brightnessScore,
            @RequestParam(required = false) Boolean accepted,
            @RequestParam(required = false) Instant capturedAt,
            @RequestParam(required = false) UUID modelId,
            @RequestParam(required = false) String modelName,
            @RequestParam(required = false) String modelVersion,
            @RequestParam(required = false) String embeddingJson,
            @RequestParam(required = false) Boolean primaryEmbedding,
            Authentication authentication) {
        return ApiResponse.success(
                "Face enrollment image uploaded and saved",
                faceVectorService.enrollWithImage(
                        actorId(authentication),
                        studentId,
                        schoolId,
                        consentRecordId,
                        file,
                        pose,
                        qualityScore,
                        blurScore,
                        brightnessScore,
                        accepted,
                        capturedAt,
                        modelId,
                        modelName,
                        modelVersion,
                        parseEmbedding(embeddingJson),
                        primaryEmbedding));
    }

    @Operation(summary = "Capture one to five face angles, store images, and save one aggregated embedding")
    @PostMapping(value = "/enrollments/multi-angle", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<MultiAngleFaceEnrollmentResponse> enrollMultiAngle(
            @RequestParam UUID studentId,
            @RequestParam(required = false) UUID schoolId,
            @RequestParam(value = "center", required = false) MultipartFile center,
            @RequestParam(value = "right", required = false) MultipartFile right,
            @RequestParam(value = "left", required = false) MultipartFile left,
            @RequestParam(value = "up", required = false) MultipartFile up,
            @RequestParam(value = "down", required = false) MultipartFile down,
            Authentication authentication) {
        return ApiResponse.success(
                "Multi-angle face enrollment saved",
                faceVectorService.enrollMultiAngle(
                        actorId(authentication),
                        studentId,
                        schoolId,
                        center,
                        right,
                        left,
                        up,
                        down));
    }

    @Operation(summary = "Recapture one to five face angles and replace the active face embedding")
    @PostMapping(value = "/enrollments/multi-angle/update", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<MultiAngleFaceEnrollmentResponse> updateMultiAngle(
            @RequestParam UUID studentId,
            @RequestParam(required = false) UUID schoolId,
            @RequestParam(value = "center", required = false) MultipartFile center,
            @RequestParam(value = "right", required = false) MultipartFile right,
            @RequestParam(value = "left", required = false) MultipartFile left,
            @RequestParam(value = "up", required = false) MultipartFile up,
            @RequestParam(value = "down", required = false) MultipartFile down,
            Authentication authentication) {
        return ApiResponse.success(
                "Multi-angle face enrollment updated",
                faceVectorService.updateMultiAngle(
                        actorId(authentication),
                        studentId,
                        schoolId,
                        center,
                        right,
                        left,
                        up,
                        down));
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

    private List<Double> parseEmbedding(String embeddingJson) {
        if (embeddingJson == null || embeddingJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(embeddingJson, new TypeReference<>() {
            });
        } catch (JsonProcessingException exception) {
            throw new com.ventourkids.common.exception.AppException(
                    "FACE-014",
                    "Embedding JSON array is invalid",
                    HttpStatus.BAD_REQUEST);
        }
    }
}
