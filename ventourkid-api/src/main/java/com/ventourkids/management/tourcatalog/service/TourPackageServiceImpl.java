package com.ventourkids.management.tourcatalog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.tourcatalog.dto.AddItineraryItemRequest;
import com.ventourkids.management.tourcatalog.dto.CreateTourPackageRequest;
import com.ventourkids.management.tourcatalog.dto.TagResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageItineraryItemResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageResponse;
import com.ventourkids.management.tourcatalog.dto.UpdateTourPackageRequest;
import com.ventourkids.management.tourcatalog.entity.Tag;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;
import com.ventourkids.management.tourcatalog.entity.TourPackageTag;
import com.ventourkids.management.tourcatalog.entity.TourPackageTagId;
import com.ventourkids.management.tourcatalog.event.TourPackageCreatedEvent;
import com.ventourkids.management.tourcatalog.event.TourPackagePublishedEvent;
import com.ventourkids.management.tourcatalog.event.TourPackageStatusChangedEvent;
import com.ventourkids.management.tourcatalog.event.TourPackageUpdatedEvent;
import com.ventourkids.management.tourcatalog.repository.TagRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageItineraryItemRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageTagRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class TourPackageServiceImpl implements TourPackageService {

    private final TourPackageRepository tourPackageRepository;
    private final TourPackageItineraryItemRepository itineraryItemRepository;
    private final ActivityRepository activityRepository;
    private final TagRepository tagRepository;
    private final TourPackageTagRepository tourPackageTagRepository;
    private final ApplicationEventPublisher eventPublisher;

    public TourPackageServiceImpl(TourPackageRepository tourPackageRepository,
            TourPackageItineraryItemRepository itineraryItemRepository,
            ActivityRepository activityRepository,
            TagRepository tagRepository,
            TourPackageTagRepository tourPackageTagRepository,
            ApplicationEventPublisher eventPublisher) {
        this.tourPackageRepository = tourPackageRepository;
        this.itineraryItemRepository = itineraryItemRepository;
        this.activityRepository = activityRepository;
        this.tagRepository = tagRepository;
        this.tourPackageTagRepository = tourPackageTagRepository;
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
        persistInlineItinerary(saved, req.getItinerary());
        eventPublisher.publishEvent(new TourPackageCreatedEvent(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    /**
     * Persists the itinerary captured together with the package at create time.
     * Enforces the same rules as {@link #addItineraryItem} plus the single
     * PICKUP/single DROPOFF invariant across the submitted list (in-memory,
     * since the rows are not yet flushed).
     */
    private void persistInlineItinerary(TourPackage tourPackage, List<CreateTourPackageRequest.ItineraryLine> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        EnumSet<ActivityKind> seenAnchors = EnumSet.noneOf(ActivityKind.class);
        for (CreateTourPackageRequest.ItineraryLine line : lines) {
            ActivityKind kind = line.getKind() != null ? line.getKind() : ActivityKind.NORMAL;
            if (kind != ActivityKind.NORMAL && !seenAnchors.add(kind)) {
                throw new AppException("PKG_ANCHOR_SLOT_EXISTS",
                        "This package already has a " + kind + " slot", HttpStatus.CONFLICT);
            }
            buildAndSaveItineraryLine(tourPackage, kind, line.getStartTime(), line.getActivityId());
        }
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

        TourPackageItineraryItem saved = buildAndSaveItineraryLine(tourPackage, kind, req.getStartTime(),
                req.getActivityId());
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
        return toItineraryResponse(saved);
    }

    /**
     * Builds and saves one itinerary stop (shared by inline create and the
     * incremental add endpoint). NORMAL requires a usable activity (two-level
     * ACTIVE check — the gap ADR-08 left to this module); PICKUP/DROPOFF are
     * generic anchor slots that carry only a time (activity resolved per-school
     * at booking time, ADR-BOOKING-student-pickup-dropoff-and-school-anchor
     * option B). The caller owns the single-anchor-per-kind guard.
     */
    private TourPackageItineraryItem buildAndSaveItineraryLine(TourPackage tourPackage, ActivityKind kind,
            Instant startTime, UUID activityId) {
        if (startTime == null) {
            throw new AppException("PKG_VALIDATION_FAILED", "startTime is required for an itinerary stop",
                    HttpStatus.BAD_REQUEST);
        }
        TourPackageItineraryItem item = new TourPackageItineraryItem();
        item.setTourPackage(tourPackage);
        item.setKind(kind);
        item.setStartTime(startTime);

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
        return itineraryItemRepository.findByTourPackage_IdOrderByStartTimeAsc(packageId).stream()
                // PICKUP always first, DROPOFF always last, NORMAL in the middle by time.
                .sorted(Comparator.comparingInt(TourPackageServiceImpl::kindRank)
                        .thenComparing(TourPackageItineraryItem::getStartTime))
                .map(this::toItineraryResponse)
                .toList();
    }

    private static int kindRank(TourPackageItineraryItem item) {
        return switch (item.getKind()) {
            case PICKUP -> 0;
            case NORMAL -> 1;
            case DROPOFF -> 2;
        };
    }

    @Override
    @Transactional
    public void attachTag(UUID packageId, UUID tagId, UUID actorAccountId) {
        TourPackage tourPackage = getOrThrow(packageId);
        Tag tag = tagRepository.findById(tagId)
                .orElseThrow(() -> new AppException("PKG_TAG_NOT_FOUND", "Referenced tag not found",
                        HttpStatus.NOT_FOUND));
        TourPackageTagId id = new TourPackageTagId(tourPackage.getId(), tag.getId());
        if (tourPackageTagRepository.existsById(id)) {
            return; // idempotent attach
        }
        TourPackageTag assignment = new TourPackageTag();
        assignment.setTourPackage(tourPackage);
        assignment.setTag(tag);
        tourPackageTagRepository.save(assignment);
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
    }

    @Override
    @Transactional
    public void detachTag(UUID packageId, UUID tagId, UUID actorAccountId) {
        getOrThrow(packageId);
        TourPackageTagId id = new TourPackageTagId(packageId, tagId);
        if (!tourPackageTagRepository.existsById(id)) {
            return; // idempotent detach
        }
        tourPackageTagRepository.deleteById(id);
        eventPublisher.publishEvent(new TourPackageUpdatedEvent(packageId, actorAccountId, Instant.now()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TagResponse> findAllTags() {
        return tagRepository.findAll().stream()
                .map(tag -> new TagResponse(tag.getId(), tag.getName(), tag.getDescription()))
                .toList();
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
        List<String> tagNames = tourPackageTagRepository.findByTourPackage_Id(tourPackage.getId()).stream()
                .map(assignment -> assignment.getTag().getName())
                .sorted()
                .toList();
        int itineraryItemCount = itineraryItemRepository
                .findByTourPackage_IdOrderByStartTimeAsc(tourPackage.getId()).size();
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
                tagNames,
                itineraryItemCount,
                tourPackage.getCreatedAt(),
                tourPackage.getUpdatedAt());
    }

    private TourPackageItineraryItemResponse toItineraryResponse(TourPackageItineraryItem item) {
        Activity activity = item.getActivity();
        if (activity == null) {
            // Generic anchor slot — no concrete activity/destination yet; render a label.
            String label = item.getKind() == ActivityKind.PICKUP
                    ? "Đón học sinh (điểm-neo trường)"
                    : "Trả học sinh (điểm-neo trường)";
            return new TourPackageItineraryItemResponse(
                    item.getId(), item.getStartTime(), item.getKind(), null, label, null, null);
        }
        return new TourPackageItineraryItemResponse(
                item.getId(),
                item.getStartTime(),
                item.getKind(),
                activity.getId(),
                activity.getName(),
                activity.getDestination().getId(),
                activity.getDestination().getName());
    }
}
