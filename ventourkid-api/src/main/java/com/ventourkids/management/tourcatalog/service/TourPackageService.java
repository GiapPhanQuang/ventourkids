package com.ventourkids.management.tourcatalog.service;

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
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Staff-side tour package operations (KTBMS-TOURPACKAGE-EDS-001 §8.1).
 * Lifecycle: DRAFT → PUBLISHED ⇄ DEACTIVATED, any non-terminal → ARCHIVED
 * (terminal). Illegal transitions throw PKG_INVALID_STATUS_TRANSITION (409).
 */
public interface TourPackageService {

    TourPackageResponse create(CreateTourPackageRequest req, UUID actorStaffProfileId, UUID actorAccountId);

    TourPackageResponse createWithImages(CreateTourPackageRequest req, MultipartFile[] images, Integer coverIndex,
            List<String> captions, UUID actorStaffProfileId, UUID actorAccountId);

    TourPackageResponse update(UUID id, UpdateTourPackageRequest req, UUID actorStaffProfileId, UUID actorAccountId);

    TourPackageResponse findById(UUID id);

    List<TourPackageResponse> findAll(TourPackageStatus statusFilter, String keyword);

    /** DRAFT | DEACTIVATED → PUBLISHED. Never requires itinerary/duration/price (ADR-09). */
    TourPackageResponse publish(UUID id, UUID actorAccountId);

    /** PUBLISHED → DEACTIVATED. */
    TourPackageResponse deactivate(UUID id, UUID actorAccountId);

    /** DEACTIVATED → PUBLISHED. */
    TourPackageResponse reactivate(UUID id, UUID actorAccountId);

    /** DRAFT | PUBLISHED | DEACTIVATED → ARCHIVED (terminal). */
    TourPackageResponse archive(UUID id, UUID actorAccountId);

    /**
     * Validates activity exists (PKG_ACTIVITY_NOT_FOUND) and that BOTH the
     * activity and its destination are ACTIVE (PKG_ACTIVITY_NOT_USABLE) —
     * the two-level check ADR-08 delegated to this module (ADR-09).
     */
    TourPackageItineraryItemResponse addItineraryItem(UUID packageId, AddItineraryItemRequest req, UUID actorAccountId);

    TourPackageItineraryItemResponse updateItineraryItem(UUID packageId, UUID itemId, UpdateItineraryItemRequest req,
            UUID actorAccountId);

    void removeItineraryItem(UUID packageId, UUID itemId, UUID actorAccountId);

    List<TourPackageItineraryItemResponse> findItineraryItems(UUID packageId);

    void attachTag(UUID packageId, String tagName, UUID actorAccountId);

    void detachTag(UUID packageId, String tagName, UUID actorAccountId);

    List<TagResponse> findAllTags();

    List<TourPackageImageResponse> findImages(UUID packageId);

    List<TourPackageImageResponse> addImages(UUID packageId, MultipartFile[] images, Integer coverIndex,
            List<String> captions, UUID actorAccountId);

    List<TourPackageImageResponse> reorderImages(UUID packageId, ReorderTourPackageImagesRequest req,
            UUID actorAccountId);

    TourPackageImageResponse setCoverImage(UUID packageId, UUID imageId, UUID actorAccountId);

    void deleteImage(UUID packageId, UUID imageId, UUID actorAccountId);
}
