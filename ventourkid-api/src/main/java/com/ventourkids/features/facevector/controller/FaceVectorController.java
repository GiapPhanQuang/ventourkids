package com.ventourkids.features.facevector.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureRequest;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureResponse;
import com.ventourkids.features.facevector.dto.FaceEnrollmentRequest;
import com.ventourkids.features.facevector.dto.FaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceEnrollStatusStudentResponse;
import com.ventourkids.features.facevector.dto.FaceNeedsEnrollStudentResponse;
import com.ventourkids.features.facevector.dto.MultiAngleFaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceSearchRequest;
import com.ventourkids.features.facevector.dto.FaceSearchResult;
import com.ventourkids.features.facevector.dto.FaceStatusResponse;
import com.ventourkids.features.attendance.security.AttendanceSecurityExpressions;
import com.ventourkids.features.facevector.service.FaceVectorService;
import com.ventourkids.features.facevector.dto.OfflineFaceTemplateResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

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

    @Operation(summary = "Enroll a student face from mobile on-device embedding (JSON body)")
    @PostMapping("/enrollments")
    public ApiResponse<FaceEnrollmentResponse> enroll(
            @Valid @RequestBody FaceEnrollmentRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Face enrollment saved",
                faceVectorService.enroll(actorId(authentication), request));
    }

    @Operation(summary = "Enroll a student face from an uploaded image (multipart)")
    @PostMapping(value = "/enrollments/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<FaceEnrollmentResponse> enrollImage(
            @RequestParam UUID studentId,
            @RequestParam UUID schoolId,
            @RequestParam(required = false) UUID consentRecordId,
            @RequestParam(value = "file") MultipartFile file,
            @RequestParam(required = false) String pose,
            @RequestParam(required = false) java.math.BigDecimal qualityScore,
            @RequestParam(required = false) Boolean accepted,
            Authentication authentication) {
        return ApiResponse.success(
                "Face enrollment saved",
                faceVectorService.enrollWithImage(
                        actorId(authentication),
                        studentId,
                        schoolId,
                        consentRecordId,
                        file,
                        pose,
                        qualityScore,
                        null,
                        null,
                        accepted,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null));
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
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image,
            // KTBMS-FACE-IMP-007: mobile's own on-device ONNX embedding for the same batch, sent
            // as a JSON array string (multipart has no native array-of-double field).
            @RequestParam(required = false) String mobileEmbeddingJson,
            @RequestParam(required = false) String mobileModelName,
            @RequestParam(required = false) String mobileModelVersion,
            Authentication authentication) {
        return ApiResponse.success(
                "Multi-angle face enrollment saved",
                faceVectorService.enrollMultiAngle(
                        actorId(authentication),
                        studentId,
                        schoolId,
                        firstPresent(center, file, image),
                        right,
                        left,
                        up,
                        down,
                        parseMobileEmbedding(mobileEmbeddingJson),
                        mobileModelName,
                        mobileModelVersion));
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
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image,
            @RequestParam(required = false) String mobileEmbeddingJson,
            @RequestParam(required = false) String mobileModelName,
            @RequestParam(required = false) String mobileModelVersion,
            Authentication authentication) {
        return ApiResponse.success(
                "Multi-angle face enrollment updated",
                faceVectorService.updateMultiAngle(
                        actorId(authentication),
                        studentId,
                        schoolId,
                        firstPresent(center, file, image),
                        right,
                        left,
                        up,
                        down,
                        parseMobileEmbedding(mobileEmbeddingJson),
                        mobileModelName,
                        mobileModelVersion));
    }

    private List<Double> parseMobileEmbedding(String mobileEmbeddingJson) {
        if (mobileEmbeddingJson == null || mobileEmbeddingJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(mobileEmbeddingJson, new TypeReference<List<Double>>() { });
        } catch (JsonProcessingException exception) {
            throw new AppException("FACE-023", "mobileEmbeddingJson is not a valid JSON array of numbers", HttpStatus.BAD_REQUEST);
        }
    }

    @Operation(summary = "Search nearest enrolled student faces by embedding")
    @PostMapping("/search")
    public ApiResponse<List<FaceSearchResult>> search(@Valid @RequestBody FaceSearchRequest request) {
        return ApiResponse.success("Face candidates retrieved", faceVectorService.search(request));
    }

    @Operation(summary = "List consented students on the teacher's assigned vehicle(s) who still lack face enrollment")
    @GetMapping("/tours/{tourId}/students/needs-enroll")
    @PreAuthorize(AttendanceSecurityExpressions.CAN_OPERATE_ATTENDANCE)
    public ApiResponse<List<FaceNeedsEnrollStudentResponse>> listStudentsNeedingFaceEnroll(
            @PathVariable UUID tourId,
            Authentication authentication) {
        return ApiResponse.success(
                "Students needing face enrollment retrieved",
                faceVectorService.listStudentsNeedingFaceEnroll(actorId(authentication), tourId));
    }

    @Operation(summary = "List consented students on the teacher's assigned vehicle(s) with face-enrollment status (includes already-enrolled, for re-capture)")
    @GetMapping("/tours/{tourId}/students")
    @PreAuthorize(AttendanceSecurityExpressions.CAN_OPERATE_ATTENDANCE)
    public ApiResponse<List<FaceEnrollStatusStudentResponse>> listStudentsForFaceEnroll(
            @PathVariable UUID tourId,
            Authentication authentication) {
        return ApiResponse.success(
                "Students for face enrollment retrieved",
                faceVectorService.listStudentsForFaceEnroll(actorId(authentication), tourId));
    }

    @Operation(summary = "Download active tour face templates for mobile offline attendance")
    @GetMapping("/offline/active-tours/{tourId}/embeddings")
    @PreAuthorize(AttendanceSecurityExpressions.CAN_OPERATE_ATTENDANCE)
    public ApiResponse<List<OfflineFaceTemplateResponse>> listOfflineTemplates(
            @PathVariable UUID tourId,
            @RequestParam(required = false) UUID operationVehicleId,
            Authentication authentication) {
        return ApiResponse.success(
                "Offline face templates retrieved",
                faceVectorService.listOfflineFaceTemplates(actorId(authentication), tourId, operationVehicleId));
    }

    @Operation(summary = "Capture face-assisted attendance and write match log")
    @PostMapping("/attendance/captures")
    @PreAuthorize(AttendanceSecurityExpressions.CAN_OPERATE_ATTENDANCE)
    public ApiResponse<FaceAttendanceCaptureResponse> captureAttendance(
            @Valid @RequestBody FaceAttendanceCaptureRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Face attendance capture processed",
                faceVectorService.captureAttendance(actorId(authentication), request));
    }

    @Operation(summary = "Capture face-assisted attendance from an uploaded camera image")
    @PostMapping(value = "/attendance/captures/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(AttendanceSecurityExpressions.CAN_OPERATE_ATTENDANCE)
    public ApiResponse<FaceAttendanceCaptureResponse> captureAttendanceImage(
            @RequestParam UUID tourId,
            @RequestParam(required = false) UUID schoolId,
            @RequestParam(required = false) UUID groupId,
            @RequestParam(required = false) UUID checkpointId,
            @RequestParam(required = false) UUID attendanceSessionId,
            @RequestParam(required = false) java.math.BigDecimal matchThreshold,
            @RequestParam(required = false) Integer topK,
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        return ApiResponse.success(
                "Face attendance capture processed",
                faceVectorService.captureAttendanceImage(
                        actorId(authentication),
                        tourId,
                        schoolId,
                        groupId,
                        checkpointId,
                        attendanceSessionId,
                        matchThreshold,
                        topK,
                        file));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    private MultipartFile firstPresent(MultipartFile... files) {
        for (MultipartFile file : files) {
            if (file != null && !file.isEmpty()) {
                return file;
            }
        }
        return null;
    }

}
