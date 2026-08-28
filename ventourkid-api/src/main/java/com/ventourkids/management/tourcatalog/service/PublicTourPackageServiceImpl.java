package com.ventourkids.management.tourcatalog.service;

import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.search.service.TourPackageSearchService;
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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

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
    private final TourPackageImageRepository tourPackageImageRepository;
    private final MediaStorageService mediaStorageService;
    private final TourPackageSearchService tourPackageSearchService;

    public PublicTourPackageServiceImpl(TourPackageRepository tourPackageRepository,
            TourPackageItineraryItemRepository itineraryItemRepository,
            TourPackageImageRepository tourPackageImageRepository,
            MediaStorageService mediaStorageService,
            TourPackageSearchService tourPackageSearchService) {
        this.tourPackageRepository = tourPackageRepository;
        this.itineraryItemRepository = itineraryItemRepository;
        this.tourPackageImageRepository = tourPackageImageRepository;
        this.mediaStorageService = mediaStorageService;
        this.tourPackageSearchService = tourPackageSearchService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicTourPackageResponse> searchPublic(String targetGrade, Integer durationDays,
            String destinationName, String tag, BigDecimal minPrice, BigDecimal maxPrice, String keyword,
            boolean summary) {
        // PUBLISHED-only comes straight from the query — everything below only narrows it.
        String gradeFilter = normalize(targetGrade);
        String destinationFilter = normalize(destinationName);
        String tagFilter = normalize(tag);
        String keywordFilter = normalize(keyword);

        boolean hasSearchFilter = gradeFilter != null
                || durationDays != null
                || destinationFilter != null
                || tagFilter != null
                || minPrice != null
                || maxPrice != null
                || keywordFilter != null;

        if (hasSearchFilter) {
            List<UUID> elasticsearchIds = tourPackageSearchService.searchPublishedPackageIds(
                    gradeFilter, durationDays, destinationFilter, tagFilter, minPrice, maxPrice, keywordFilter, 500);
            if (elasticsearchIds != null && !elasticsearchIds.isEmpty()) {
                return packageResponsesByIds(elasticsearchIds, summary)
                    .stream()
                    .filter(pkg -> matchesPublicFilters(pkg, gradeFilter, durationDays, destinationFilter,
                            tagFilter, minPrice, maxPrice, null))
                    .toList();
            }
        }

        // PUBLISHED-only comes straight from the query â€” everything below only narrows it.
        List<TourPackage> published = tourPackageRepository.findByStatusOrderByNameAsc(TourPackageStatus.PUBLISHED);
        return toResponses(published, summary).stream()
                .filter(pkg -> matchesPublicFilters(pkg, gradeFilter, durationDays, destinationFilter,
                        tagFilter, minPrice, maxPrice, keywordFilter))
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
                .findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(tourPackage.getId());
        List<TourPackageImage> images = tourPackageImageRepository
                .findByTourPackage_IdOrderBySortOrderAscCreatedAtAsc(tourPackage.getId());
        return toResponse(tourPackage, items, images);
    }

    private PublicTourPackageResponse toResponse(
            TourPackage tourPackage,
            List<TourPackageItineraryItem> items,
            List<TourPackageImage> images) {
        return toResponse(tourPackage, items, images, null);
    }

    private PublicTourPackageResponse toResponse(
            TourPackage tourPackage,
            List<TourPackageItineraryItem> items,
            List<TourPackageImage> images,
            Map<UUID, String> imageUrlsByDocumentId) {
        // Anchor slots (PICKUP/DROPOFF) have no partner destination — exclude them here.
        List<String> destinationNames = items.stream()
                .filter(item -> item.getActivity() != null)
                .map(item -> item.getActivity().getDestination().getName())
                .distinct()
                .toList();

        List<String> tagNames = java.util.Arrays.stream(tourPackage.getTags()).sorted().toList();

        List<PublicTourPackageResponse.PublicItineraryItemResponse> itinerary = sortForPublicDisplay(items).stream()
                .map(PublicTourPackageServiceImpl::toPublicItineraryItem)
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
                images.stream()
                        .map(image -> imageUrlsByDocumentId == null
                                ? toImageResponse(image)
                                : toImageResponse(image, imageUrlsByDocumentId))
                        .toList(),
                destinationNames,
                tagNames,
                itinerary);
    }

    private List<PublicTourPackageResponse> packageResponsesByIds(List<UUID> packageIds, boolean summary) {
        Map<UUID, TourPackage> packagesById = tourPackageRepository
                .findByIdInAndStatus(packageIds, TourPackageStatus.PUBLISHED)
                .stream()
                .collect(Collectors.toMap(TourPackage::getId, Function.identity()));

        return packageIds.stream()
                .distinct()
                .map(packagesById::get)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.collectingAndThen(Collectors.toList(), packages -> toResponses(packages, summary)));
    }

    private List<PublicTourPackageResponse> toResponses(List<TourPackage> tourPackages, boolean summary) {
        if (tourPackages.isEmpty()) {
            return List.of();
        }
        List<UUID> packageIds = tourPackages.stream().map(TourPackage::getId).toList();
        Map<UUID, List<TourPackageItineraryItem>> itemsByPackageId = itineraryItemRepository
                .findByTourPackage_IdInOrderByTourPackage_IdAscSortOrderAscDayNoAscTimeOfDayAsc(packageIds)
                .stream()
                .collect(Collectors.groupingBy(item -> item.getTourPackage().getId()));
        Map<UUID, List<TourPackageImage>> imagesByPackageId = tourPackageImageRepository
                .findByTourPackage_IdInOrderByTourPackage_IdAscSortOrderAscCreatedAtAsc(packageIds)
                .stream()
                .collect(Collectors.groupingBy(image -> image.getTourPackage().getId()));
        Map<UUID, String> imageUrlsByDocumentId = mediaStorageService.generatePresignedGetUrls(
                imagesByPackageId.values()
                        .stream()
                        .flatMap(List::stream)
                        .filter(image -> !summary
                                || summaryImages(imagesByPackageId.get(image.getTourPackage().getId())).contains(image))
                        .map(TourPackageImage::getDocumentMetadataId)
                        .toList());

        return tourPackages.stream()
                .map(tourPackage -> toResponse(
                        tourPackage,
                        itemsByPackageId.getOrDefault(tourPackage.getId(), Collections.emptyList()),
                        summary
                                ? summaryImages(imagesByPackageId.getOrDefault(tourPackage.getId(), Collections.emptyList()))
                                : imagesByPackageId.getOrDefault(tourPackage.getId(), Collections.emptyList()),
                        imageUrlsByDocumentId))
                .toList();
    }

    private List<TourPackageImage> summaryImages(List<TourPackageImage> images) {
        if (images.isEmpty()) {
            return List.of();
        }
        return images.stream()
                .filter(TourPackageImage::isCover)
                .findFirst()
                .or(() -> images.stream().findFirst())
                .map(List::of)
                .orElseGet(List::of);
    }

    private boolean matchesPublicFilters(
            PublicTourPackageResponse pkg,
            String gradeFilter,
            Integer durationDays,
            String destinationFilter,
            String tagFilter,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String keywordFilter) {
        return (gradeFilter == null || (pkg.targetGrade() != null && pkg.targetGrade().equalsIgnoreCase(gradeFilter)))
                && (durationDays == null || durationDays.equals(pkg.durationDays()))
                && (destinationFilter == null || pkg.destinationNames().stream()
                        .anyMatch(name -> name.toLowerCase().contains(destinationFilter.toLowerCase())))
                && (tagFilter == null || pkg.tagNames().stream().anyMatch(name -> name.equalsIgnoreCase(tagFilter)))
                && (minPrice == null || (pkg.basePrice() != null && pkg.basePrice().compareTo(minPrice) >= 0))
                && (maxPrice == null || (pkg.basePrice() != null && pkg.basePrice().compareTo(maxPrice) <= 0))
                && (keywordFilter == null
                        || pkg.name().toLowerCase().contains(keywordFilter.toLowerCase())
                        || (pkg.description() != null && pkg.description().toLowerCase().contains(keywordFilter.toLowerCase()))
                        || pkg.destinationNames().stream().anyMatch(name -> name.toLowerCase().contains(keywordFilter.toLowerCase()))
                        || pkg.tagNames().stream().anyMatch(name -> name.toLowerCase().contains(keywordFilter.toLowerCase())));
    }

    private TourPackageImageResponse toImageResponse(TourPackageImage image) {
        return toImageResponse(image, mediaStorageService.generatePresignedGetUrl(image.getDocumentMetadataId()));
    }

    private TourPackageImageResponse toImageResponse(TourPackageImage image, Map<UUID, String> urlsByDocumentId) {
        return toImageResponse(image, urlsByDocumentId.get(image.getDocumentMetadataId()));
    }

    private TourPackageImageResponse toImageResponse(TourPackageImage image, String url) {
        return new TourPackageImageResponse(
                image.getId(),
                image.getDocumentMetadataId(),
                url,
                image.getCaption(),
                image.getSortOrder(),
                image.isCover());
    }

    private String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    /** Guest-facing timeline: chronological by day/time (not admin sort_order). */
    static List<TourPackageItineraryItem> sortForPublicDisplay(List<TourPackageItineraryItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        List<TourPackageItineraryItem> sorted = new ArrayList<>(items);
        sorted.sort(Comparator
                .comparingInt(TourPackageItineraryItem::getDayNo)
                .thenComparing(TourPackageItineraryItem::getTimeOfDay,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingInt(PublicTourPackageServiceImpl::kindRank)
                .thenComparingInt(TourPackageItineraryItem::getSortOrder));
        return sorted;
    }

    private static int kindRank(TourPackageItineraryItem item) {
        ActivityKind kind = item.getKind() != null ? item.getKind() : ActivityKind.NORMAL;
        return switch (kind) {
            case PICKUP -> 0;
            case NORMAL -> 1;
            case DROPOFF -> 2;
        };
    }

    private static PublicTourPackageResponse.PublicItineraryItemResponse toPublicItineraryItem(
            TourPackageItineraryItem item) {
        ActivityKind kind = item.getKind() != null ? item.getKind() : ActivityKind.NORMAL;
        String activityName = null;
        String destinationName = null;
        if (item.getActivity() != null) {
            activityName = item.getActivity().getName();
            if (item.getActivity().getDestination() != null) {
                destinationName = item.getActivity().getDestination().getName();
            }
        }
        String title = resolvePublicTitle(item, kind, activityName);
        return new PublicTourPackageResponse.PublicItineraryItemResponse(
                item.getId(),
                item.getDayNo(),
                item.getTimeOfDay(),
                kind.name(),
                title,
                activityName,
                destinationName,
                StringUtils.hasText(item.getDescription()) ? item.getDescription().trim() : null);
    }

    private static String resolvePublicTitle(TourPackageItineraryItem item, ActivityKind kind, String activityName) {
        if (StringUtils.hasText(item.getTitle())) {
            return item.getTitle().trim();
        }
        if (kind == ActivityKind.PICKUP) {
            return "Đón học sinh tại trường";
        }
        if (kind == ActivityKind.DROPOFF) {
            return "Trả học sinh tại trường";
        }
        return activityName;
    }
}
