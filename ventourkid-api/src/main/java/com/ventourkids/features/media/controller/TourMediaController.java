package com.ventourkids.features.media.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.media.dto.MediaCommentRequest;
import com.ventourkids.features.media.dto.MediaItemResponse;
import com.ventourkids.features.media.dto.MediaTimelineFilter;
import com.ventourkids.features.media.dto.MediaUploadResponse;
import com.ventourkids.features.media.dto.ModerateMediaRequest;
import com.ventourkids.features.media.dto.PolicyMediaActionRequest;
import com.ventourkids.features.media.dto.UpdateMediaRequest;
import com.ventourkids.features.media.service.TourMediaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.UUID;

@Tag(name = "Tour Media", description = "Upload, timeline, moderation, and InsightFace-based student photo classification")
@RestController
@RequestMapping("/api/v1/media")
public class TourMediaController {
    private final TourMediaService tourMediaService;

    public TourMediaController(TourMediaService tourMediaService) {
        this.tourMediaService = tourMediaService;
    }

    @Operation(summary = "Accompanying parent uploads tour media")
    @PostMapping(value = "/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MediaUploadResponse> uploadAsAccompanyingParent(
            @RequestParam UUID tourId,
            @RequestParam(required = false) UUID activityId,
            @RequestParam(required = false) UUID checkpointId,
            @RequestParam(required = false) UUID groupId,
            @RequestParam(required = false) String caption,
            @RequestPart("file") MultipartFile file,
            Authentication authentication) {
        MediaUploadResponse response = tourMediaService.uploadAsAccompanyingParent(
                actorId(authentication),
                actorRole(authentication),
                authorities(authentication),
                tourId,
                activityId,
                checkpointId,
                groupId,
                caption,
                file);
        return ApiResponse.success("Media uploaded", response);
    }

    @Operation(summary = "Upload multiple tour media files in one request")
    @PostMapping(value = "/uploads/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<List<MediaUploadResponse>> uploadBatch(
            @RequestParam UUID tourId,
            @RequestParam(required = false) UUID activityId,
            @RequestParam(required = false) UUID checkpointId,
            @RequestParam(required = false) UUID groupId,
            @RequestParam(required = false) String caption,
            @RequestPart("files") List<MultipartFile> files,
            Authentication authentication) {
        List<MediaUploadResponse> response = tourMediaService.uploadBatchAsAccompanyingParent(
                actorId(authentication),
                actorRole(authentication),
                authorities(authentication),
                tourId,
                activityId,
                checkpointId,
                groupId,
                caption,
                files);
        return ApiResponse.success("Media files uploaded", response);
    }

    @Operation(summary = "List approved media timeline for a tour")
    @GetMapping("/tours/{tourId}")
    public ApiResponse<Page<MediaItemResponse>> getTourTimeline(
            @PathVariable UUID tourId,
            @RequestParam(defaultValue = "ALL") MediaTimelineFilter filter,
            @RequestParam(required = false) UUID studentId,
            @RequestParam(required = false) String studentName,
            @RequestParam(required = false) UUID activityId,
            @RequestParam(required = false) UUID checkpointId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            Authentication authentication) {
        Page<MediaItemResponse> response = tourMediaService.getTourTimeline(
                actorId(authentication),
                authorities(authentication),
                tourId,
                filter,
                studentId,
                studentName,
                activityId,
                checkpointId,
                pageable);
        return ApiResponse.success("Media timeline retrieved", response);
    }

    @Operation(summary = "Get one approved media item")
    @GetMapping("/{mediaId}")
    public ApiResponse<MediaItemResponse> getMedia(
            @PathVariable UUID mediaId,
            Authentication authentication) {
        MediaItemResponse response = tourMediaService.getMedia(actorId(authentication), authorities(authentication), mediaId);
        return ApiResponse.success("Media retrieved", response);
    }

    @Operation(summary = "Download approved media file (authenticated proxy; avoids S3 CORS)")
    @GetMapping("/{mediaId}/download")
    public org.springframework.http.ResponseEntity<byte[]> downloadMedia(
            @PathVariable UUID mediaId,
            Authentication authentication) {
        var payload = tourMediaService.downloadApprovedMedia(
                actorId(authentication), authorities(authentication), mediaId);
        String safeName = payload.filename() == null
                ? "tour-media.bin"
                : payload.filename().replaceAll("[\\r\\n\"]", "_");
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + safeName + "\"")
                .contentType(org.springframework.http.MediaType.parseMediaType(payload.contentType()))
                .contentLength(payload.bytes().length)
                .body(payload.bytes());
    }

    @Operation(summary = "Update media metadata")
    @PatchMapping("/{mediaId}")
    public ApiResponse<MediaItemResponse> updateMedia(
            @PathVariable UUID mediaId,
            @Valid @RequestBody UpdateMediaRequest request,
            Authentication authentication) {
        MediaItemResponse response = tourMediaService.updateMedia(
                actorId(authentication),
                authorities(authentication),
                mediaId,
                request);
        return ApiResponse.success("Media updated", response);
    }

    @Operation(summary = "Toggle current account like on a media item")
    @PostMapping("/{mediaId}/like")
    public ApiResponse<MediaItemResponse> toggleLike(
            @PathVariable UUID mediaId,
            Authentication authentication) {
        MediaItemResponse response = tourMediaService.toggleLike(
                actorId(authentication),
                authorities(authentication),
                mediaId);
        return ApiResponse.success("Media like updated", response);
    }

    @Operation(summary = "Add a comment to a media item")
    @PostMapping("/{mediaId}/comments")
    public ApiResponse<MediaItemResponse> addComment(
            @PathVariable UUID mediaId,
            @Valid @RequestBody MediaCommentRequest request,
            Authentication authentication) {
        MediaItemResponse response = tourMediaService.addComment(
                actorId(authentication),
                authorities(authentication),
                mediaId,
                request);
        return ApiResponse.success("Media comment saved", response);
    }

    @Operation(summary = "List media waiting for moderation")
    @GetMapping("/review-queue")
    public ApiResponse<Page<MediaItemResponse>> getReviewQueue(
            @RequestParam(required = false) UUID tourId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            Authentication authentication) {
        Page<MediaItemResponse> response = tourMediaService.getReviewQueue(
                actorId(authentication),
                authorities(authentication),
                tourId,
                pageable);
        return ApiResponse.success("Review queue retrieved", response);
    }

    @Operation(summary = "Approve or reject media")
    @PostMapping("/{mediaId}/moderation")
    public ApiResponse<MediaItemResponse> moderate(
            @PathVariable UUID mediaId,
            @Valid @RequestBody ModerateMediaRequest request,
            Authentication authentication) {
        MediaItemResponse response = tourMediaService.moderate(
                actorId(authentication),
                authorities(authentication),
                mediaId,
                request);
        return ApiResponse.success("Media moderation saved", response);
    }

    @Operation(summary = "Retry InsightFace processing for an image media item")
    @PostMapping("/{mediaId}/face-processing/retry")
    public ApiResponse<MediaItemResponse> retryFaceProcessing(
            @PathVariable UUID mediaId,
            Authentication authentication) {
        MediaItemResponse response = tourMediaService.retryFaceProcessing(
                actorId(authentication),
                authorities(authentication),
                mediaId);
        return ApiResponse.success("Face processing retried", response);
    }

    @Operation(summary = "Hide media because of policy or privacy issue")
    @PostMapping("/{mediaId}/hide")
    public ApiResponse<MediaItemResponse> hideByPolicy(
            @PathVariable UUID mediaId,
            @Valid @RequestBody PolicyMediaActionRequest request,
            Authentication authentication) {
        MediaItemResponse response = tourMediaService.hideByPolicy(
                actorId(authentication),
                authorities(authentication),
                mediaId,
                request);
        return ApiResponse.success("Media hidden by policy", response);
    }

    @Operation(summary = "Delete media because of retention or privacy policy")
    @PostMapping("/{mediaId}/delete-by-policy")
    public ApiResponse<MediaItemResponse> deleteByPolicy(
            @PathVariable UUID mediaId,
            @Valid @RequestBody PolicyMediaActionRequest request,
            Authentication authentication) {
        MediaItemResponse response = tourMediaService.deleteByPolicy(
                actorId(authentication),
                authorities(authentication),
                mediaId,
                request);
        return ApiResponse.success("Media deleted by policy", response);
    }

    @Operation(summary = "Delete media as uploader or admin (MEDIA_MANAGE)")
    @DeleteMapping("/{mediaId}")
    public ApiResponse<MediaItemResponse> deleteOwnOrAdmin(
            @PathVariable UUID mediaId,
            Authentication authentication) {
        MediaItemResponse response = tourMediaService.deleteOwnOrAdmin(
                actorId(authentication),
                authorities(authentication),
                mediaId);
        return ApiResponse.success("Media deleted", response);
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    private String actorRole(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(Object::toString)
                .filter(authority -> authority.startsWith("ROLE_"))
                .findFirst()
                .map(authority -> authority.replace("ROLE_", "").replace("[", "").replace("]", ""))
                .orElse("PARENT");
    }

    private Set<String> authorities(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(Object::toString)
                .collect(Collectors.toUnmodifiableSet());
    }
}
