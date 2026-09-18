package com.ventourkids.management.tourcatalog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.event.ActivityCreatedEvent;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.repository.DestinationRepository;
import com.ventourkids.management.tourcatalog.TourPackageItinerarySort;
import com.ventourkids.management.tourcatalog.TourPackageItineraryValidation;
import com.ventourkids.management.tourcatalog.TourPackageItineraryValidation.ScheduleStop;
import com.ventourkids.management.tourcatalog.dto.AddItineraryItemRequest;
import com.ventourkids.management.tourcatalog.dto.CreateTourPackageRequest;
import com.ventourkids.management.tourcatalog.dto.ReorderTourPackageImagesRequest;
import com.ventourkids.management.tourcatalog.dto.TagResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageItineraryItemResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageImageResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageResponse;
import com.ventourkids.management.tourcatalog.dto.UpdateItineraryItemRequest;
import com.ventourkids.management.tourcatalog.dto.UpdateTourPackageRequest;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageImage;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;
import com.ventourkids.management.tourcatalog.event.TourPackageCreatedEvent;
import com.ventourkids.management.tourcatalog.event.TourPackagePublishedEvent;
import com.ventourkids.management.tourcatalog.event.TourPackageStatusChangedEvent;
import com.ventourkids.management.tourcatalog.event.TourPackageUpdatedEvent;
import com.ventourkids.management.tourcatalog.repository.TourPackageImageRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageItineraryItemRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class TourPackageServiceImpl implements TourPackageService {
    private static final int MAX_IMAGE_COUNT_PER_REQUEST = 10;
    private static final long MAX_IMAGE_BYTES = 10L * 1024L * 1024L;
    private static final Set<String> SUPPORTED_IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final TourPackageRepository tourPackageRepository;
    private final TourPackageItineraryItemRepository itineraryItemRepository;
    private final ActivityRepository activityRepository;
    private final DestinationRepository destinationRepository;
    private final TourPackageImageRepository tourPackageImageRepository;
    private final MediaStorageService mediaStorageService;
    private final ApplicationEventPublisher eventPublisher;

    public TourPackageServiceImpl(TourPackageRepository tourPackageRepository,
            TourPackageItineraryItemRepository itineraryItemRepository,
            ActivityRepository activityRepository,
            DestinationRepository destinationRepository,
            TourPackageImageRepository tourPackageImageRepository,
            MediaStorageService mediaStorageService,
            ApplicationEventPublisher eventPublisher) {
        this.tourPackageRepository = tourPackageRepository;
        this.itineraryItemRepository = itineraryItemRepository;
        this.activityRepository = activityRepository;
        this.destinationRepository = destinationRepository;
        this.tourPackageImageRepository = tourPackageImageRepository;
        this.mediaStorageService = mediaStorageService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public TourPackageResponse create(CreateTourPackageRequest req, UUID actorStaffProfileId, UUID actorAccountId) {
        TourPackage tourPackage = new TourPackage();
        applyFields(tourPackage, req.getName(), req.getTargetGrade(), req.getDescription(),
                req.getDurationDays(), req.getMinCapacity(), req.getMaxCapacity(), req.getBasePrice());
        validateCapacityRange(req.getMinCapacity(), req.getMaxCapacity());
        tourPackage.setStatus(TourPackageStatus.DRAFT);
        tourPackage.setCreatedByStaffProfileId(actorStaffProfileId);

        TourPackage saved = tourPackageRepository.save(tourPackage);
        persistInlineItinerary(saved, req, actorAccountId);
        eventPublisher.publishEvent(new TourPackageCreatedEvent(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional
    public TourPackageResponse createWithImages(CreateTourPackageRequest req, MultipartFile[] images,
            Integer coverIndex, List<String> captions, UUID actorStaffProfileId, UUID actorAccountId) {
        validateImages(images);
        TourPackage tourPackage = new TourPackage();
        applyFields(tourPackage, req.getName(), req.getTargetGrade(), req.getDescription(),
                req.getDurationDays(), req.getMinCapacity(), req.getMaxCapacity(), req.getBasePrice());
        validateCapacityRange(req.getMinCapacity(), req.getMaxCapacity());
        tourPackage.setStatus(TourPackageStatus.DRAFT);
        tourPackage.setCreatedByStaffProfileId(actorStaffProfileId);

        TourPackage saved = tourPackageRepository.save(tourPackage);
        persistInlineItinerary(saved, req, actorAccountId);
        persistImages(saved, normalizedImages(images), coverIndex, captions, actorAccountId,
                tourPackageImageRepository.countByTourPackage_Id(saved.getId()));
        eventPublisher.publishEvent(new TourPackageCreatedEvent(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    /**
     * Persists the itinerary captured together with the package at create time.
     * Enforces the same rules as {@link #addItineraryItem} plus the single
     * PICKUP/single DROPOFF invariant across the submitted list (in-memory,
     * since the rows are not yet flushed).
     */
    private void persistInlineItinerary(TourPackage tourPackage, CreateTourPackageRequest req, UUID actorAccountId) {
        List<CreateTourPackageRequest.ItineraryLine> lines = req.getItinerary();
        Map<String, Activity> inlineActivities = persistInlineActivities(req.getActivities(), actorAccountId);
        if (lines == null || lines.isEmpty()) {
            return;
        }
        assertInlineItineraryDestinationBlocks(lines, inlineActivities);
        EnumSet<ActivityKind> seenAnchors = EnumSet.noneOf(ActivityKind.class);
        for (CreateTourPackageRequest.ItineraryLine line : lines) {
            ActivityKind kind = line.getKind() != null ? line.getKind() : ActivityKind.NORMAL;
            if (kind != ActivityKind.NORMAL && !seenAnchors.add(kind)) {
                throw new AppException("PKG_ANCHOR_SLOT_EXISTS",
                        "This package already has a " + kind + " slot", HttpStatus.CONFLICT);
            }
            UUID activityId = line.getActivityId();
            if (kind == ActivityKind.NORMAL && activityId == null && StringUtils.hasText(line.getActivityClientKey())) {
                Activity activity = inlineActivities.get(line.getActivityClientKey().trim());
                if (activity == null) {
                    throw new AppException("PKG_ACTIVITY_NOT_FOUND", "Inline activity template not found",
                            HttpStatus.BAD_REQUEST);
                }
                activityId = activity.getId();
            }
            buildAndSaveItineraryLine(tourPackage, kind, line.getDayNo(), line.getTimeOfDay(), activityId,
                    line.getTitle(), line.getDescription(), line.getSortOrder());
        }
    }

    private Map<String, Activity> persistInlineActivities(
            List<CreateTourPackageRequest.ActivityTemplateLine> activities, UUID actorAccountId) {
        if (activities == null || activities.isEmpty()) {
            return Map.of();
        }
        Map<String, Activity> savedByClientKey = new LinkedHashMap<>();
        for (CreateTourPackageRequest.ActivityTemplateLine line : activities) {
            String clientKey = StringUtils.hasText(line.getClientKey()) ? line.getClientKey().trim() : null;
            if (clientKey == null || savedByClientKey.containsKey(clientKey)) {
                throw new AppException("PKG_ACTIVITY_CLIENT_KEY_INVALID",
                        "Inline activity clientKey must be unique", HttpStatus.BAD_REQUEST);
            }
            if (!StringUtils.hasText(line.getName()) || line.getDestinationId() == null) {
                throw new AppException("PKG_ACTIVITY_REQUIRED",
                        "Inline activity requires name and destinationId", HttpStatus.BAD_REQUEST);
            }
            Destination destination = destinationRepository.findById(line.getDestinationId())
                    .orElseThrow(() -> new AppException("ACT_DESTINATION_NOT_FOUND",
                            "Destination not found", HttpStatus.NOT_FOUND));
            if (destination.getStatus() != DestinationStatus.ACTIVE) {
                throw new AppException("ACT_DESTINATION_NOT_ACTIVE",
                        "Destination must be ACTIVE to create activity", HttpStatus.CONFLICT);
            }
            Activity activity = new Activity();
            activity.setName(line.getName().trim());
            activity.setDetail(StringUtils.hasText(line.getDetail()) ? line.getDetail().trim() : null);
            activity.setDestination(destination);
            activity.setStatus(ActivityStatus.ACTIVE);
            Activity saved = activityRepository.save(activity);
            eventPublisher.publishEvent(new ActivityCreatedEvent(saved.getId(), actorAccountId, Instant.now()));
            savedByClientKey.put(clientKey, saved);
        }
        return savedByClientKey;
    }

    @Override
    @Transactional
    public TourPackageResponse update(UUID id, UpdateTourPackageRequest req, UUID actorStaffProfileId,
            UUID actorAccountId) {
        TourPackage tourPackage = getOrThrow(id);
        applyFields(tourPackage, req.getName(), req.getTargetGrade(), req.getDescription(),
                req.getDurationDays(), req.getMinCapacity(), req.getMaxCapacity(), req.getBasePrice());
        validateCapacityRange(req.getMinCapacity(), req.getMaxCapacity());
        tourPackage.setUpdatedByStaffProfileId(actorStaffProfileId);

        TourPackage saved = tourPackageRepository.save(tourPackage);
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public TourPackageResponse findById(UUID id) {
        return toResponse(getOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TourPackageResponse> findAll(TourPackageStatus statusFilter, String keyword) {
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;

        List<TourPackage> packages;
        if (statusFilter != null && normalizedKeyword != null) {
            packages = tourPackageRepository
                    .findByStatusAndNameContainingIgnoreCaseOrderByNameAsc(statusFilter, normalizedKeyword);
        } else if (statusFilter != null) {
            packages = tourPackageRepository.findByStatusOrderByNameAsc(statusFilter);
        } else if (normalizedKeyword != null) {
            packages = tourPackageRepository.findByNameContainingIgnoreCaseOrderByNameAsc(normalizedKeyword);
        } else {
            packages = tourPackageRepository.findAllByOrderByNameAsc();
        }
        return packages.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public TourPackageResponse publish(UUID id, UUID actorAccountId) {
        assertPackageItineraryDestinationBlocks(id);
        // Deliberately NO requirement on itinerary items / duration / price —
        // a package may be published with basic info only (ADR-09 §Consequences).
        TourPackage tourPackage = transition(id, "publish",
                Set.of(TourPackageStatus.DRAFT, TourPackageStatus.DEACTIVATED), TourPackageStatus.PUBLISHED,
                actorAccountId);
        eventPublisher.publishEvent(new TourPackagePublishedEvent(tourPackage.getId(), actorAccountId, Instant.now()));
        return toResponse(tourPackage);
    }

    @Override
    @Transactional
    public TourPackageResponse deactivate(UUID id, UUID actorAccountId) {
        return toResponse(transition(id, "deactivate",
                Set.of(TourPackageStatus.PUBLISHED), TourPackageStatus.DEACTIVATED, actorAccountId));
    }

    @Override
    @Transactional
    public TourPackageResponse reactivate(UUID id, UUID actorAccountId) {
        TourPackage tourPackage = transition(id, "reactivate",
                Set.of(TourPackageStatus.DEACTIVATED), TourPackageStatus.PUBLISHED, actorAccountId);
        eventPublisher.publishEvent(new TourPackagePublishedEvent(tourPackage.getId(), actorAccountId, Instant.now()));
        return toResponse(tourPackage);
    }

    @Override
    @Transactional
    public TourPackageResponse archive(UUID id, UUID actorAccountId) {
        return toResponse(transition(id, "archive",
                Set.of(TourPackageStatus.DRAFT, TourPackageStatus.PUBLISHED, TourPackageStatus.DEACTIVATED),
                TourPackageStatus.ARCHIVED, actorAccountId));
    }

    @Override
    @Transactional
    public TourPackageItineraryItemResponse addItineraryItem(UUID packageId, AddItineraryItemRequest req,
            UUID actorAccountId) {
        TourPackage tourPackage = getOrThrow(packageId);
        ActivityKind kind = req.getKind() != null ? req.getKind() : ActivityKind.NORMAL;

        // Generic anchor slot: a package holds at most one PICKUP and one DROPOFF.
        if (kind != ActivityKind.NORMAL
                && itineraryItemRepository.existsByTourPackage_IdAndKind(packageId, kind)) {
            throw new AppException("PKG_ANCHOR_SLOT_EXISTS",
                    "This package already has a " + kind + " slot", HttpStatus.CONFLICT);
        }

        if (kind == ActivityKind.NORMAL && req.getActivityId() != null) {
            assertItineraryAllowsNewNormalStop(packageId, req.getDayNo(), req.getTimeOfDay(), req.getSortOrder(),
                    req.getActivityId());
        }

        TourPackageItineraryItem saved = buildAndSaveItineraryLine(tourPackage, kind, req.getDayNo(), req.getTimeOfDay(),
                req.getActivityId(), req.getTitle(), req.getDescription(), req.getSortOrder());
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
        return toItineraryResponse(saved);
    }

    @Override
    @Transactional
    public TourPackageItineraryItemResponse updateItineraryItem(UUID packageId, UUID itemId,
            UpdateItineraryItemRequest req, UUID actorAccountId) {
        List<TourPackageItineraryItem> allItems = itineraryItemRepository
                .findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(packageId);
        TourPackageItineraryItem item = allItems.stream()
                .filter(existing -> existing.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new AppException("PKG_ITINERARY_ITEM_NOT_FOUND",
                        "Itinerary item not found", HttpStatus.NOT_FOUND));
        if (req.getDayNo() != null) {
            if (req.getDayNo() < 1) {
                throw new AppException("PKG_VALIDATION_FAILED", "dayNo must be >= 1", HttpStatus.BAD_REQUEST);
            }
            item.setDayNo(req.getDayNo());
        }
        if (req.getTimeOfDay() != null) {
            item.setTimeOfDay(req.getTimeOfDay());
        }
        if (req.getTitle() != null) {
            item.setTitle(StringUtils.hasText(req.getTitle()) ? req.getTitle().trim() : null);
        }
        if (req.getDescription() != null) {
            item.setDescription(StringUtils.hasText(req.getDescription()) ? req.getDescription().trim() : null);
        }
        if (req.getSortOrder() != null) {
            item.setSortOrder(req.getSortOrder());
        }
        ActivityKind kind = item.getKind() != null ? item.getKind() : ActivityKind.NORMAL;
        if (kind == ActivityKind.NORMAL) {
            TourPackageItineraryValidation.assertNoDestinationInterleaving(
                    TourPackageItineraryValidation.fromItems(allItems));
        }
        TourPackageItineraryItem saved = itineraryItemRepository.save(item);
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
        return toItineraryResponse(saved);
    }

    /**
     * Builds and saves one itinerary stop (shared by inline create and the
     * incremental add endpoint). NORMAL requires a usable activity (two-level
     * ACTIVE check); PICKUP/DROPOFF are generic anchor slots that carry only a
     * relative day+time (activity resolved per-school at booking time).
     */
    private TourPackageItineraryItem buildAndSaveItineraryLine(TourPackage tourPackage, ActivityKind kind,
            Integer dayNo, LocalTime timeOfDay, UUID activityId, String title, String description, Integer sortOrder) {
        if (timeOfDay == null) {
            throw new AppException("PKG_VALIDATION_FAILED", "timeOfDay is required for an itinerary stop",
                    HttpStatus.BAD_REQUEST);
        }
        int resolvedDayNo = dayNo != null ? dayNo : 1;
        if (resolvedDayNo < 1) {
            throw new AppException("PKG_VALIDATION_FAILED", "dayNo must be >= 1", HttpStatus.BAD_REQUEST);
        }
        TourPackageItineraryItem item = new TourPackageItineraryItem();
        item.setTourPackage(tourPackage);
        item.setKind(kind);
        item.setDayNo(resolvedDayNo);
        item.setTimeOfDay(timeOfDay);
        item.setTitle(StringUtils.hasText(title) ? title.trim() : null);
        item.setDescription(StringUtils.hasText(description) ? description.trim() : null);
        item.setSortOrder(sortOrder != null ? sortOrder : 0);

        if (kind == ActivityKind.NORMAL) {
            if (activityId == null) {
                throw new AppException("PKG_ACTIVITY_REQUIRED", "activityId is required for a NORMAL itinerary stop",
                        HttpStatus.BAD_REQUEST);
            }
            Activity activity = activityRepository.findById(activityId)
                    .orElseThrow(() -> new AppException("PKG_ACTIVITY_NOT_FOUND", "Referenced activity not found",
                            HttpStatus.NOT_FOUND));
            if (activity.getStatus() != ActivityStatus.ACTIVE
                    || activity.getDestination().getStatus() != DestinationStatus.ACTIVE) {
                throw new AppException("PKG_ACTIVITY_NOT_USABLE",
                        "Activity is not usable (inactive activity or inactive destination)", HttpStatus.CONFLICT);
            }
            item.setActivity(activity);
        } else {
            item.setActivity(null);
        }

        return itineraryItemRepository.save(item);
    }

    private void assertPackageItineraryDestinationBlocks(UUID packageId) {
        List<TourPackageItineraryItem> items = itineraryItemRepository
                .findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(packageId);
        TourPackageItineraryValidation.assertNoDestinationInterleaving(TourPackageItineraryValidation.fromItems(items));
    }

    private void assertInlineItineraryDestinationBlocks(List<CreateTourPackageRequest.ItineraryLine> lines,
            Map<String, Activity> inlineActivities) {
        List<ScheduleStop> stops = new ArrayList<>();
        for (CreateTourPackageRequest.ItineraryLine line : lines) {
            ActivityKind kind = line.getKind() != null ? line.getKind() : ActivityKind.NORMAL;
            if (kind != ActivityKind.NORMAL) {
                continue;
            }
            String destinationKey = resolveInlineDestinationKey(line, inlineActivities);
            if (!StringUtils.hasText(destinationKey)) {
                continue;
            }
            stops.add(new ScheduleStop(
                    line.getDayNo() != null ? line.getDayNo() : 1,
                    line.getTimeOfDay(),
                    line.getSortOrder() != null ? line.getSortOrder() : 0,
                    destinationKey));
        }
        TourPackageItineraryValidation.assertNoDestinationInterleaving(stops);
    }

    private String resolveInlineDestinationKey(CreateTourPackageRequest.ItineraryLine line,
            Map<String, Activity> inlineActivities) {
        if (line.getActivityId() == null && StringUtils.hasText(line.getActivityClientKey())) {
            Activity inline = inlineActivities.get(line.getActivityClientKey().trim());
            if (inline != null && inline.getDestination() != null) {
                return inline.getDestination().getId().toString();
            }
        }
        if (line.getActivityId() != null) {
            return activityRepository.findById(line.getActivityId())
                    .map(activity -> activity.getDestination().getId().toString())
                    .orElse("");
        }
        return "";
    }

    private void assertItineraryAllowsNewNormalStop(UUID packageId, Integer dayNo, LocalTime timeOfDay,
            Integer sortOrder, UUID activityId) {
        Activity activity = activityRepository.findById(activityId)
                .orElseThrow(() -> new AppException("PKG_ACTIVITY_NOT_FOUND", "Referenced activity not found",
                        HttpStatus.NOT_FOUND));
        if (activity.getDestination() == null) {
            return;
        }
        List<ScheduleStop> stops = new ArrayList<>(TourPackageItineraryValidation.fromItems(
                itineraryItemRepository.findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(packageId)));
        stops.add(new ScheduleStop(
                dayNo != null ? dayNo : 1,
                timeOfDay,
                sortOrder != null ? sortOrder : 0,
                activity.getDestination().getId().toString()));
        TourPackageItineraryValidation.assertNoDestinationInterleaving(stops);
    }

    @Override
    @Transactional
    public void removeItineraryItem(UUID packageId, UUID itemId, UUID actorAccountId) {
        TourPackageItineraryItem item = itineraryItemRepository.findById(itemId)
                .filter(existing -> existing.getTourPackage().getId().equals(packageId))
                .orElseThrow(() -> new AppException("PKG_TOURPACKAGE_NOT_FOUND", "Tour package not found",
                        HttpStatus.NOT_FOUND));
        // The only real delete in the module — an itinerary row is composition
        // data, not master data (KTBMS-TOURPACKAGE-EDS-001 §9.1 note).
        itineraryItemRepository.delete(item);
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TourPackageItineraryItemResponse> findItineraryItems(UUID packageId) {
        getOrThrow(packageId);
        return itineraryItemRepository.findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(packageId).stream()
                .sorted(TourPackageItinerarySort.comparator())
                .map(this::toItineraryResponse)
                .toList();
    }

    @Override
    @Transactional
    public void attachTag(UUID packageId, String tagName, UUID actorAccountId) {
        if (!StringUtils.hasText(tagName)) {
            throw new AppException("PKG_TAG_INVALID", "Tag name must not be blank", HttpStatus.BAD_REQUEST);
        }
        TourPackage tourPackage = getOrThrow(packageId);
        String normalized = tagName.trim();
        String[] existing = tourPackage.getTags();
        for (String t : existing) {
            if (t.equalsIgnoreCase(normalized)) {
                return; // idempotent attach
            }
        }
        String[] updated = Arrays.copyOf(existing, existing.length + 1);
        updated[existing.length] = normalized;
        tourPackage.setTags(updated);
        tourPackageRepository.save(tourPackage);
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
    }

    @Override
    @Transactional
    public void detachTag(UUID packageId, String tagName, UUID actorAccountId) {
        if (!StringUtils.hasText(tagName)) {
            return;
        }
        TourPackage tourPackage = getOrThrow(packageId);
        String normalized = tagName.trim();
        String[] existing = tourPackage.getTags();
        String[] updated = Arrays.stream(existing)
                .filter(t -> !t.equalsIgnoreCase(normalized))
                .toArray(String[]::new);
        if (updated.length == existing.length) {
            return; // idempotent detach
        }
        tourPackage.setTags(updated);
        tourPackageRepository.save(tourPackage);
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TagResponse> findAllTags() {
        return List.of();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TourPackageImageResponse> findImages(UUID packageId) {
        getOrThrow(packageId);
        return imageResponses(packageId);
    }

    @Override
    @Transactional
    public List<TourPackageImageResponse> addImages(UUID packageId, MultipartFile[] images, Integer coverIndex,
            List<String> captions, UUID actorAccountId) {
        validateImages(images);
        TourPackage tourPackage = getOrThrow(packageId);
        long existingCount = tourPackageImageRepository.countByTourPackage_Id(packageId);
        persistImages(tourPackage, normalizedImages(images), coverIndex, captions, actorAccountId, existingCount);
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
        return imageResponses(packageId);
    }

    @Override
    @Transactional
    public List<TourPackageImageResponse> reorderImages(UUID packageId, ReorderTourPackageImagesRequest req,
            UUID actorAccountId) {
        getOrThrow(packageId);
        Map<UUID, Integer> requestedOrder = req.getImages().stream()
                .collect(java.util.stream.Collectors.toMap(
                        ReorderTourPackageImagesRequest.ImageOrder::getId,
                        ReorderTourPackageImagesRequest.ImageOrder::getSortOrder));
        List<TourPackageImage> existing = tourPackageImageRepository
                .findByTourPackage_IdOrderBySortOrderAscCreatedAtAsc(packageId);
        if (!requestedOrder.keySet().equals(existing.stream()
                .map(TourPackageImage::getId)
                .collect(java.util.stream.Collectors.toSet()))) {
            throw new AppException("PKG_IMAGE_REORDER_MISMATCH",
                    "Reorder request must include every image in this tour package", HttpStatus.BAD_REQUEST);
        }
        existing.forEach(image -> image.setSortOrder(requestedOrder.get(image.getId())));
        tourPackageImageRepository.saveAll(existing);
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
        return imageResponses(packageId);
    }

    @Override
    @Transactional
    public TourPackageImageResponse setCoverImage(UUID packageId, UUID imageId, UUID actorAccountId) {
        getOrThrow(packageId);
        List<TourPackageImage> images = tourPackageImageRepository
                .findByTourPackage_IdOrderBySortOrderAscCreatedAtAsc(packageId);
        TourPackageImage cover = images.stream()
                .filter(image -> image.getId().equals(imageId))
                .findFirst()
                .orElseThrow(() -> new AppException("PKG_IMAGE_NOT_FOUND", "Tour package image not found",
                        HttpStatus.NOT_FOUND));
        setSingleCover(images, cover);
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
        return toImageResponse(cover);
    }

    @Override
    @Transactional
    public void deleteImage(UUID packageId, UUID imageId, UUID actorAccountId) {
        getOrThrow(packageId);
        TourPackageImage image = tourPackageImageRepository.findByIdAndTourPackage_Id(imageId, packageId)
                .orElseThrow(() -> new AppException("PKG_IMAGE_NOT_FOUND", "Tour package image not found",
                        HttpStatus.NOT_FOUND));
        boolean wasCover = image.isCover();
        tourPackageImageRepository.delete(image);
        tourPackageImageRepository.flush();
        if (wasCover) {
            List<TourPackageImage> remaining = tourPackageImageRepository
                    .findByTourPackage_IdOrderBySortOrderAscCreatedAtAsc(packageId);
            if (!remaining.isEmpty()) {
                setSingleCover(remaining, remaining.get(0));
            }
        }
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
    }

    private TourPackage transition(UUID id, String action, Set<TourPackageStatus> allowedFrom,
            TourPackageStatus toStatus, UUID actorAccountId) {
        TourPackage tourPackage = getOrThrow(id);
        TourPackageStatus fromStatus = tourPackage.getStatus();
        // ARCHIVED is terminal — it is never in any allowedFrom set (ADR-09).
        if (!allowedFrom.contains(fromStatus)) {
            throw new AppException("PKG_INVALID_STATUS_TRANSITION",
                    "Cannot " + action + " a tour package in status " + fromStatus, HttpStatus.CONFLICT);
        }
        tourPackage.setStatus(toStatus);
        TourPackage saved = tourPackageRepository.save(tourPackage);
        eventPublisher.publishEvent(new TourPackageStatusChangedEvent(
                saved.getId(), fromStatus, toStatus, actorAccountId, Instant.now()));
        return saved;
    }

    private void validateCapacityRange(Integer minCapacity, Integer maxCapacity) {
        if (minCapacity != null && maxCapacity != null && maxCapacity < minCapacity) {
            throw new AppException("PKG_VALIDATION_FAILED", "maxCapacity must be greater than or equal to minCapacity",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private void validateImages(MultipartFile[] images) {
        List<MultipartFile> files = normalizedImages(images);
        if (files.size() > MAX_IMAGE_COUNT_PER_REQUEST) {
            throw new AppException("PKG_IMAGE_LIMIT_EXCEEDED",
                    "A tour package can upload at most 10 images per request", HttpStatus.BAD_REQUEST);
        }
        for (MultipartFile file : files) {
            if (file.getSize() > MAX_IMAGE_BYTES) {
                throw new AppException("PKG_IMAGE_TOO_LARGE",
                        "Each tour package image must be 10MB or smaller", HttpStatus.BAD_REQUEST);
            }
            if (!SUPPORTED_IMAGE_TYPES.contains(file.getContentType())) {
                throw new AppException("PKG_IMAGE_UNSUPPORTED_TYPE",
                        "Tour package images must be JPEG, PNG, or WebP", HttpStatus.BAD_REQUEST);
            }
        }
    }

    private List<MultipartFile> normalizedImages(MultipartFile[] images) {
        if (images == null || images.length == 0) {
            return List.of();
        }
        List<MultipartFile> files = new ArrayList<>();
        for (MultipartFile image : images) {
            if (image != null && !image.isEmpty()) {
                files.add(image);
            }
        }
        return files;
    }

    private void persistImages(TourPackage tourPackage, List<MultipartFile> images, Integer coverIndex,
            List<String> captions, UUID actorAccountId, long existingCount) {
        if (images.isEmpty()) {
            return;
        }
        int selectedCoverIndex = coverIndex == null ? (existingCount == 0 ? 0 : -1) : coverIndex;
        if (selectedCoverIndex >= images.size() || selectedCoverIndex < -1) {
            throw new AppException("PKG_IMAGE_COVER_INDEX_INVALID", "coverIndex is outside the uploaded image list",
                    HttpStatus.BAD_REQUEST);
        }
        if (selectedCoverIndex >= 0) {
            clearCover(tourPackage.getId());
        }

        int sortBase = (int) existingCount;
        for (int i = 0; i < images.size(); i++) {
            MultipartFile file = images.get(i);
            DocumentMetadata metadata = uploadImage(file, tourPackage.getId());
            TourPackageImage image = new TourPackageImage();
            image.setTourPackage(tourPackage);
            image.setDocumentMetadataId(metadata.getId());
            image.setCaption(captionAt(captions, i));
            image.setSortOrder(sortBase + i);
            image.setCover(i == selectedCoverIndex);
            image.setCreatedByAccountId(actorAccountId);
            tourPackageImageRepository.save(image);
        }
    }

    private DocumentMetadata uploadImage(MultipartFile file, UUID tourPackageId) {
        try {
            return mediaStorageService.uploadTourPackageImage(
                    file.getBytes(),
                    file.getOriginalFilename(),
                    file.getContentType(),
                    tourPackageId);
        } catch (IOException exception) {
            throw new AppException("PKG_IMAGE_UPLOAD_FAILED", "Failed to read tour package image",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private String captionAt(List<String> captions, int index) {
        if (captions == null || index >= captions.size()) {
            return null;
        }
        String caption = captions.get(index);
        return StringUtils.hasText(caption) ? caption.trim() : null;
    }

    private void clearCover(UUID packageId) {
        List<TourPackageImage> existing = tourPackageImageRepository
                .findByTourPackage_IdOrderBySortOrderAscCreatedAtAsc(packageId);
        existing.forEach(image -> image.setCover(false));
        tourPackageImageRepository.saveAll(existing);
        tourPackageImageRepository.flush();
    }

    private void setSingleCover(List<TourPackageImage> images, TourPackageImage cover) {
        images.forEach(image -> image.setCover(false));
        tourPackageImageRepository.saveAll(images);
        tourPackageImageRepository.flush();
        cover.setCover(true);
        tourPackageImageRepository.save(cover);
    }

    private void applyFields(TourPackage tourPackage, String name, String targetGrade, String description,
            Integer durationDays, Integer minCapacity, Integer maxCapacity, java.math.BigDecimal basePrice) {
        tourPackage.setName(name);
        tourPackage.setTargetGrade(targetGrade);
        tourPackage.setDescription(description);
        tourPackage.setDurationDays(durationDays);
        tourPackage.setMinCapacity(minCapacity);
        tourPackage.setMaxCapacity(maxCapacity);
        tourPackage.setBasePrice(basePrice);
    }

    private TourPackage getOrThrow(UUID id) {
        return tourPackageRepository.findById(id)
                .orElseThrow(() -> new AppException("PKG_TOURPACKAGE_NOT_FOUND", "Tour package not found",
                        HttpStatus.NOT_FOUND));
    }

    private TourPackageResponse toResponse(TourPackage tourPackage) {
        List<String> tagNames = Arrays.stream(tourPackage.getTags()).sorted().toList();
        int itineraryItemCount = itineraryItemRepository
                .findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(tourPackage.getId()).size();
        return new TourPackageResponse(
                tourPackage.getId(),
                tourPackage.getName(),
                tourPackage.getTargetGrade(),
                tourPackage.getDescription(),
                tourPackage.getDurationDays(),
                tourPackage.getMinCapacity(),
                tourPackage.getMaxCapacity(),
                tourPackage.getBasePrice(),
                tourPackage.getStatus(),
                imageResponses(tourPackage.getId()),
                tagNames,
                itineraryItemCount,
                tourPackage.getCreatedAt(),
                tourPackage.getUpdatedAt());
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

    private TourPackageItineraryItemResponse toItineraryResponse(TourPackageItineraryItem item) {
        Activity activity = item.getActivity();
        if (activity == null) {
            // Generic anchor slot — no concrete activity/destination yet; render a label.
            String label = item.getKind() == ActivityKind.PICKUP
                    ? "Đón học sinh tại trường"
                    : "Trả học sinh tại trường";
            return new TourPackageItineraryItemResponse(
                    item.getId(), item.getDayNo(), item.getTimeOfDay(), item.getKind(),
                    item.getTitle(), item.getDescription(), item.getSortOrder(),
                    null, label, null, null);
        }
        return new TourPackageItineraryItemResponse(
                item.getId(),
                item.getDayNo(),
                item.getTimeOfDay(),
                item.getKind(),
                item.getTitle(),
                item.getDescription(),
                item.getSortOrder(),
                activity.getId(),
                activity.getName(),
                activity.getDestination().getId(),
                activity.getDestination().getName());
    }
}
