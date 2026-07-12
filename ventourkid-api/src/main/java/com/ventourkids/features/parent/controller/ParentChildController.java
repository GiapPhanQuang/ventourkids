package com.ventourkids.features.parent.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.parent.dto.ChildProfileResponse;
import com.ventourkids.features.parent.dto.ConsentResponse;
import com.ventourkids.features.parent.dto.LinkChildByFaceRequest;
import com.ventourkids.features.parent.dto.LinkChildByFaceResponse;
import com.ventourkids.features.parent.dto.LinkChildDetailsRequest;
import com.ventourkids.features.parent.dto.LinkChildRequest;
import com.ventourkids.features.parent.dto.LinkChildResponse;
import com.ventourkids.features.parent.dto.ParentFaceSampleRequest;
import com.ventourkids.features.parent.dto.ParentFaceSampleResponse;
import com.ventourkids.features.parent.dto.ParentStudentSearchResponse;
import com.ventourkids.features.parent.dto.UpdateConsentRequest;
import com.ventourkids.features.parent.service.ParentChildService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "Parent Children", description = "Parent-child linking, consent, media, and tour history")
@RestController
@RequestMapping("/api/v1/parents")
public class ParentChildController {
    private final ParentChildService parentChildService;

    public ParentChildController(ParentChildService parentChildService) {
        this.parentChildService = parentChildService;
    }

    @Operation(summary = "Link parent account to a child by verified identifiers")
    @PostMapping("/link-child")
    public ApiResponse<LinkChildResponse> linkChild(
            @Valid @RequestBody LinkChildRequest request,
            Authentication authentication) {
        return ApiResponse.success("Child linked", parentChildService.linkChild(actorId(authentication), request));
    }

    @Operation(summary = "Search students by ID, student code, or name before parent linking")
    @GetMapping("/link-child/search")
    public ApiResponse<List<ParentStudentSearchResponse>> searchChildren(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String studentId,
            @RequestParam(required = false) String name,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication) {
        return ApiResponse.success(
                "Students retrieved",
                parentChildService.searchChildren(actorId(authentication), query, studentId, name, size));
    }

    @Operation(summary = "Link parent account to a selected child by student ID")
    @PostMapping("/link-child/{studentId}")
    public ApiResponse<LinkChildResponse> linkChildByStudentId(
            @PathVariable UUID studentId,
            @RequestBody(required = false) LinkChildDetailsRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Child linked",
                parentChildService.linkChildByStudentId(actorId(authentication), studentId, request));
    }

    @Operation(summary = "Link parent account to a child by scanning the child's face")
    @PostMapping("/link-child/face")
    public ApiResponse<LinkChildByFaceResponse> linkChildByFace(
            @Valid @RequestBody LinkChildByFaceRequest request,
            Authentication authentication) {
        return ApiResponse.success("Child linked by face", parentChildService.linkChildByFace(actorId(authentication), request));
    }

    @Operation(summary = "View linked child profile")
    @GetMapping("/children/{studentId}")
    public ApiResponse<ChildProfileResponse> getChildProfile(
            @PathVariable UUID studentId,
            Authentication authentication) {
        return ApiResponse.success(
                "Child profile retrieved",
                parentChildService.getChildProfile(actorId(authentication), studentId));
    }

    @Operation(summary = "List linked child profiles for the current parent")
    @GetMapping("/children")
    public ApiResponse<List<ChildProfileResponse>> getLinkedChildren(Authentication authentication) {
        return ApiResponse.success(
                "Linked child profiles retrieved",
                parentChildService.getLinkedChildren(actorId(authentication)));
    }

    @Operation(summary = "Revoke face attendance consent for a linked child")
    @PutMapping("/children/{studentId}/consents/face")
    public ApiResponse<ConsentResponse> revokeFaceConsent(
            @PathVariable UUID studentId,
            @Valid @RequestBody UpdateConsentRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Face consent updated",
                parentChildService.revokeFaceConsent(actorId(authentication), studentId, request));
    }

    @Operation(summary = "Revoke face, media, or tracker consent for a linked child")
    @PutMapping("/children/{studentId}/consents/{consentType}")
    public ApiResponse<ConsentResponse> revokeConsent(
            @PathVariable UUID studentId,
            @PathVariable String consentType,
            @Valid @RequestBody UpdateConsentRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Child consent updated",
                parentChildService.revokeConsent(actorId(authentication), studentId, consentType, request));
    }

    @Operation(summary = "Submit a child face sample for teacher review")
    @PostMapping("/children/{studentId}/face/samples")
    public ApiResponse<ParentFaceSampleResponse> submitFaceSample(
            @PathVariable UUID studentId,
            @Valid @RequestBody ParentFaceSampleRequest request,
            Authentication authentication) {
        return ApiResponse.success(
                "Face sample submitted",
                parentChildService.submitFaceSample(actorId(authentication), studentId, request));
    }

    @Operation(summary = "Upload and submit a child face sample for attendance enrollment")
    @PostMapping(value = "/children/{studentId}/face/samples/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ParentFaceSampleResponse> uploadFaceSample(
            @PathVariable UUID studentId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) Instant capturedAt,
            Authentication authentication) {
        return ApiResponse.success(
                "Face sample uploaded",
                parentChildService.uploadFaceSample(actorId(authentication), studentId, file, capturedAt));
    }

    @Operation(summary = "View current or upcoming tour for a linked child")
    @GetMapping("/children/{studentId}/tours/current")
    public ApiResponse<Map<String, Object>> getCurrentTour(
            @PathVariable UUID studentId,
            Authentication authentication) {
        return ApiResponse.success(
                "Current tour retrieved",
                parentChildService.getCurrentTour(actorId(authentication), studentId));
    }

    @Operation(summary = "View post-tour history for a linked child")
    @GetMapping("/children/{studentId}/tours/history")
    public ApiResponse<List<Map<String, Object>>> getTourHistory(
            @PathVariable UUID studentId,
            @RequestParam(required = false) Integer year,
            Authentication authentication) {
        return ApiResponse.success(
                "Tour history retrieved",
                parentChildService.getTourHistory(actorId(authentication), studentId, year));
    }

    @Operation(summary = "View approved media tagged to a linked child")
    @GetMapping("/children/{studentId}/media")
    public ApiResponse<Map<String, Object>> getApprovedMedia(
            @PathVariable UUID studentId,
            @RequestParam(required = false) UUID tourId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return ApiResponse.success(
                "Child media retrieved",
                parentChildService.getApprovedMedia(actorId(authentication), studentId, tourId, page, size));
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
