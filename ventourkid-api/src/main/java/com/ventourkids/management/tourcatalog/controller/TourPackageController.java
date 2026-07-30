package com.ventourkids.management.tourcatalog.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.tourcatalog.dto.AddItineraryItemRequest;
import com.ventourkids.management.tourcatalog.dto.CreateTourPackageRequest;
import com.ventourkids.management.tourcatalog.dto.ReorderTourPackageImagesRequest;
import com.ventourkids.management.tourcatalog.dto.TagResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageItineraryItemResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageImageResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageResponse;
import com.ventourkids.management.tourcatalog.dto.UpdateItineraryItemRequest;
import com.ventourkids.management.tourcatalog.dto.UpdateTourPackageRequest;
import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;
import com.ventourkids.management.tourcatalog.service.TourPackageService;
import com.ventourkids.common.exception.AppException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Staff-side tour package management (KTBMS-TOURPACKAGE-EDS-001 §9.1).
 * Permission-based authorization (ADR-05). The itinerary-item and tag DELETEs
 * are the only real deletes in the catalog modules — they remove composition
 * rows, not master data.
 */
@RestController
@RequestMapping("/api/v1")
public class TourPackageController {

    private final TourPackageService tourPackageService;
    private final TourCatalogActorResolver actorResolver;
    private final ObjectMapper objectMapper;

    public TourPackageController(TourPackageService tourPackageService, TourCatalogActorResolver actorResolver,
            ObjectMapper objectMapper) {
        this.tourPackageService = tourPackageService;
        this.actorResolver = actorResolver;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/tour-packages")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<TourPackageResponse>> create(@Valid @RequestBody CreateTourPackageRequest req,
            Authentication authentication) {
        TourCatalogActorResolver.TourCatalogActor actor = actorResolver.resolve(authentication);
        TourPackageResponse response = tourPackageService.create(req, actor.staffProfileId(), actor.accountId());
        return ResponseEntity.status(201).body(ApiResponse.success("Tour package created successfully", response));
    }

    @PostMapping(value = "/tour-packages/with-images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<TourPackageResponse>> createWithImages(
            @Valid @RequestPart("package") CreateTourPackageRequest req,
            @RequestPart(value = "images", required = false) MultipartFile[] images,
            @RequestParam(value = "coverIndex", required = false) Integer coverIndex,
            @RequestParam(value = "captions", required = false) String captions,
            Authentication authentication) {
        TourCatalogActorResolver.TourCatalogActor actor = actorResolver.resolve(authentication);
        TourPackageResponse response = tourPackageService.createWithImages(
                req, images, coverIndex, parseCaptions(captions), actor.staffProfileId(), actor.accountId());
        return ResponseEntity.status(201).body(ApiResponse.success("Tour package created successfully", response));
    }

    @GetMapping("/tour-packages")
    @PreAuthorize("hasAuthority('TOURPACKAGE_VIEW')")
    public ResponseEntity<ApiResponse<List<TourPackageResponse>>> findAll(
            @RequestParam(required = false) TourPackageStatus status,
            @RequestParam(required = false) String keyword) {
        List<TourPackageResponse> response = tourPackageService.findAll(status, keyword);
        return ResponseEntity.ok(ApiResponse.success("Tour packages retrieved successfully", response));
    }

    @GetMapping("/tour-packages/{id}")
    @PreAuthorize("hasAuthority('TOURPACKAGE_VIEW')")
    public ResponseEntity<ApiResponse<TourPackageResponse>> findById(@PathVariable UUID id) {
        TourPackageResponse response = tourPackageService.findById(id);
        return ResponseEntity.ok(ApiResponse.success("Tour package retrieved successfully", response));
    }

    @PatchMapping("/tour-packages/{id}")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<TourPackageResponse>> update(@PathVariable UUID id,
            @Valid @RequestBody UpdateTourPackageRequest req, Authentication authentication) {
        TourCatalogActorResolver.TourCatalogActor actor = actorResolver.resolve(authentication);
        TourPackageResponse response = tourPackageService.update(id, req, actor.staffProfileId(), actor.accountId());
        return ResponseEntity.ok(ApiResponse.success("Tour package updated successfully", response));
    }

    @PatchMapping("/tour-packages/{id}/publish")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<TourPackageResponse>> publish(@PathVariable UUID id,
            Authentication authentication) {
        TourPackageResponse response = tourPackageService.publish(id, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Tour package published successfully", response));
    }

    @PatchMapping("/tour-packages/{id}/deactivate")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<TourPackageResponse>> deactivate(@PathVariable UUID id,
            Authentication authentication) {
        TourPackageResponse response = tourPackageService.deactivate(id, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Tour package deactivated successfully", response));
    }

    @PatchMapping("/tour-packages/{id}/reactivate")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<TourPackageResponse>> reactivate(@PathVariable UUID id,
            Authentication authentication) {
        TourPackageResponse response = tourPackageService.reactivate(id, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Tour package reactivated successfully", response));
    }

    @PatchMapping("/tour-packages/{id}/archive")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<TourPackageResponse>> archive(@PathVariable UUID id,
            Authentication authentication) {
        TourPackageResponse response = tourPackageService.archive(id, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Tour package archived successfully", response));
    }

    @PostMapping("/tour-packages/{id}/itinerary-items")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<TourPackageItineraryItemResponse>> addItineraryItem(@PathVariable UUID id,
            @Valid @RequestBody AddItineraryItemRequest req, Authentication authentication) {
        TourPackageItineraryItemResponse response = tourPackageService.addItineraryItem(id, req,
                actorAccountId(authentication));
        return ResponseEntity.status(201).body(ApiResponse.success("Itinerary item added successfully", response));
    }

    @PatchMapping("/tour-packages/{id}/itinerary-items/{itemId}")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<TourPackageItineraryItemResponse>> updateItineraryItem(@PathVariable UUID id,
            @PathVariable UUID itemId, @Valid @RequestBody UpdateItineraryItemRequest req,
            Authentication authentication) {
        TourPackageItineraryItemResponse response = tourPackageService.updateItineraryItem(id, itemId, req,
                actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Itinerary item updated successfully", response));
    }

    @DeleteMapping("/tour-packages/{id}/itinerary-items/{itemId}")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<Void>> removeItineraryItem(@PathVariable UUID id, @PathVariable UUID itemId,
            Authentication authentication) {
        tourPackageService.removeItineraryItem(id, itemId, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Itinerary item removed successfully"));
    }

    @GetMapping("/tour-packages/{id}/itinerary-items")
    @PreAuthorize("hasAuthority('TOURPACKAGE_VIEW')")
    public ResponseEntity<ApiResponse<List<TourPackageItineraryItemResponse>>> findItineraryItems(
            @PathVariable UUID id) {
        List<TourPackageItineraryItemResponse> response = tourPackageService.findItineraryItems(id);
        return ResponseEntity.ok(ApiResponse.success("Itinerary items retrieved successfully", response));
    }

    @GetMapping("/tour-packages/{id}/images")
    @PreAuthorize("hasAuthority('TOURPACKAGE_VIEW')")
    public ResponseEntity<ApiResponse<List<TourPackageImageResponse>>> findImages(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Tour package images retrieved successfully",
                tourPackageService.findImages(id)));
    }

    @PostMapping(value = "/tour-packages/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<List<TourPackageImageResponse>>> addImages(
            @PathVariable UUID id,
            @RequestPart("images") MultipartFile[] images,
            @RequestParam(value = "coverIndex", required = false) Integer coverIndex,
            @RequestParam(value = "captions", required = false) String captions,
            Authentication authentication) {
        return ResponseEntity.status(201).body(ApiResponse.success(
                "Tour package images uploaded successfully",
                tourPackageService.addImages(id, images, coverIndex, parseCaptions(captions),
                        actorAccountId(authentication))));
    }

    @PatchMapping("/tour-packages/{id}/images/reorder")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<List<TourPackageImageResponse>>> reorderImages(
            @PathVariable UUID id,
            @Valid @RequestBody ReorderTourPackageImagesRequest req,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                "Tour package images reordered successfully",
                tourPackageService.reorderImages(id, req, actorAccountId(authentication))));
    }

    @PatchMapping("/tour-packages/{id}/images/{imageId}/cover")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<TourPackageImageResponse>> setCoverImage(
            @PathVariable UUID id,
            @PathVariable UUID imageId,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                "Tour package cover image updated successfully",
                tourPackageService.setCoverImage(id, imageId, actorAccountId(authentication))));
    }

    @DeleteMapping("/tour-packages/{id}/images/{imageId}")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<Void>> deleteImage(
            @PathVariable UUID id,
            @PathVariable UUID imageId,
            Authentication authentication) {
        tourPackageService.deleteImage(id, imageId, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Tour package image deleted successfully"));
    }

    @PostMapping("/tour-packages/{id}/tags/{tag}")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<Void>> attachTag(@PathVariable UUID id, @PathVariable String tag,
            Authentication authentication) {
        tourPackageService.attachTag(id, tag, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Tag attached successfully"));
    }

    @DeleteMapping("/tour-packages/{id}/tags/{tag}")
    @PreAuthorize("hasAuthority('TOURPACKAGE_MANAGE')")
    public ResponseEntity<ApiResponse<Void>> detachTag(@PathVariable UUID id, @PathVariable String tag,
            Authentication authentication) {
        tourPackageService.detachTag(id, tag, actorAccountId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Tag detached successfully"));
    }

    @GetMapping("/tags")
    @PreAuthorize("hasAuthority('TOURPACKAGE_VIEW')")
    public ResponseEntity<ApiResponse<List<TagResponse>>> findAllTags() {
        List<TagResponse> response = tourPackageService.findAllTags();
        return ResponseEntity.ok(ApiResponse.success("Tags retrieved successfully", response));
    }

    private UUID actorAccountId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    private List<String> parseCaptions(String captions) {
        if (captions == null || captions.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(captions, new TypeReference<List<String>>() {
            });
        } catch (JsonProcessingException exception) {
            throw new AppException("PKG_IMAGE_CAPTIONS_INVALID", "captions must be a JSON string array",
                    HttpStatus.BAD_REQUEST);
        }
    }
}
