package com.ventourkids.management.tourcatalog.service;

import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.tourcatalog.dto.PublicTourPackageResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageImageResponse;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageImage;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;
import com.ventourkids.management.tourcatalog.repository.TourPackageImageRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageItineraryItemRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageTagRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Public reads. The PUBLISHED-only invariant is enforced at the repository
 * layer ({@code findByStatus.../findByIdAndStatus} — never post-filtered from a
 * broader result). The remaining filters are convenience-only and applied on
 * the already-PUBLISHED list (small catalog; not security relevant).
 */
@Service
public class PublicTourPackageServiceImpl implements PublicTourPackageService {

    private final TourPackageRepository tourPackageRepository;
    private final TourPackageItineraryItemRepository itineraryItemRepository;
    private final TourPackageTagRepository tourPackageTagRepository;
    private final TourPackageImageRepository tourPackageImageRepository;
    private final MediaStorageService mediaStorageService;

    public PublicTourPackageServiceImpl(TourPackageRepository tourPackageRepository,
            TourPackageItineraryItemRepository itineraryItemRepository,
            TourPackageTagRepository tourPackageTagRepository,
            TourPackageImageRepository tourPackageImageRepository,
            MediaStorageService mediaStorageService) {
        this.tourPackageRepository = tourPackageRepository;
        this.itineraryItemRepository = itineraryItemRepository;
        this.tourPackageTagRepository = tourPackageTagRepository;
        this.tourPackageImageRepository = tourPackageImageRepository;
        this.mediaStorageService = mediaStorageService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicTourPackageResponse> searchPublic(String targetGrade, Integer durationDays,
            String destinationName, String tag, BigDecimal minPrice, BigDecimal maxPrice, String keyword) {
        // PUBLISHED-only comes straight from the query — everything below only narrows it.
        List<TourPackage> published = tourPackageRepository.findByStatusOrderByNameAsc(TourPackageStatus.PUBLISHED);

        String gradeFilter = normalize(targetGrade);
        String destinationFilter = normalize(destinationName);
        String tagFilter = normalize(tag);
        String keywordFilter = normalize(keyword);

        return published.stream()
                .map(this::toResponse)
                .filter(pkg -> gradeFilter == null
                        || (pkg.targetGrade() != null && pkg.targetGrade().equalsIgnoreCase(gradeFilter)))
                .filter(pkg -> durationDays == null || durationDays.equals(pkg.durationDays()))
                .filter(pkg -> destinationFilter == null || pkg.destinationNames().stream()
                        .anyMatch(name -> name.toLowerCase().contains(destinationFilter.toLowerCase())))
                .filter(pkg -> tagFilter == null || pkg.tagNames().stream()
                        .anyMatch(name -> name.equalsIgnoreCase(tagFilter)))
                .filter(pkg -> minPrice == null
                        || (pkg.basePrice() != null && pkg.basePrice().compareTo(minPrice) >= 0))
                .filter(pkg -> maxPrice == null
                        || (pkg.basePrice() != null && pkg.basePrice().compareTo(maxPrice) <= 0))
                .filter(pkg -> keywordFilter == null
                        || pkg.name().toLowerCase().contains(keywordFilter.toLowerCase()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PublicTourPackageResponse findPublicById(UUID id) {
        // findByIdAndStatus makes a DRAFT/ARCHIVED/DEACTIVATED package
        // indistinguishable from a missing one — deliberate (EDS-001 §9.3).
        TourPackage tourPackage = tourPackageRepository.findByIdAndStatus(id, TourPackageStatus.PUBLISHED)
                .orElseThrow(() -> new AppException("PKG_TOURPACKAGE_NOT_FOUND", "Tour package not found",
                        HttpStatus.NOT_FOUND));
        return toResponse(tourPackage);
    }

    @Override
    @Transactional(readOnly = true)
    public long countPublished() {
        return tourPackageRepository.countByStatus(TourPackageStatus.PUBLISHED);
    }

    private PublicTourPackageResponse toResponse(TourPackage tourPackage) {
        List<TourPackageItineraryItem> items = itineraryItemRepository
                .findByTourPackage_IdOrderBySortOrderAscStartTimeAsc(tourPackage.getId());

        // Anchor slots (PICKUP/DROPOFF) have no partner destination — exclude them here.
        List<String> destinationNames = items.stream()
                .filter(item -> item.getActivity() != null)
                .map(item -> item.getActivity().getDestination().getName())
                .distinct()
                .toList();

        List<String> tagNames = tourPackageTagRepository.findByTourPackage_Id(tourPackage.getId()).stream()
                .map(assignment -> assignment.getTag().getName())
                .sorted()
                .toList();

        List<PublicTourPackageResponse.PublicItineraryItemResponse> itinerary = items.stream()
                .map(item -> item.getActivity() != null
                        ? new PublicTourPackageResponse.PublicItineraryItemResponse(
                                item.getStartTime(),
                                item.getActivity().getName(),
                                item.getActivity().getDestination().getName())
                        : new PublicTourPackageResponse.PublicItineraryItemResponse(
                                item.getStartTime(),
                                item.getKind() == ActivityKind.PICKUP
                                        ? "Đón học sinh tại trường"
                                        : "Trả học sinh tại trường",
                                null))
                .toList();

        // NOTE: no status / createdBy / updatedBy fields here — public payload (ADR-09).
        return new PublicTourPackageResponse(
                tourPackage.getId(),
                tourPackage.getName(),
                tourPackage.getTargetGrade(),
                tourPackage.getDescription(),
                tourPackage.getDurationDays(),
                tourPackage.getMinCapacity(),
                tourPackage.getMaxCapacity(),
                tourPackage.getBasePrice(),
                imageResponses(tourPackage.getId()),
                destinationNames,
                tagNames,
                itinerary);
    }

    private List<TourPackageImageResponse> imageResponses(UUID packageId) {
        return tourPackageImageRepository.findByTourPackage_IdOrderBySortOrderAscCreatedAtAsc(packageId).stream()
                .map(this::toImageResponse)
                .toList();
    }

    private TourPackageImageResponse toImageResponse(TourPackageImage image) {
        return new TourPackageImageResponse(
                image.getId(),
                image.getDocumentMetadataId(),
                mediaStorageService.generatePresignedGetUrl(image.getDocumentMetadataId()),
                image.getCaption(),
                image.getSortOrder(),
                image.isCover());
    }

    private String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
