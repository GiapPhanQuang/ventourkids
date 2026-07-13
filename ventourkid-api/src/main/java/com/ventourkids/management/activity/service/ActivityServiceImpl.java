package com.ventourkids.management.activity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.activity.dto.ActivityResponse;
import com.ventourkids.management.activity.dto.CreateActivityRequest;
import com.ventourkids.management.activity.dto.UpdateActivityRequest;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.event.ActivityCreatedEvent;
import com.ventourkids.management.activity.event.ActivityStatusChangedEvent;
import com.ventourkids.management.activity.event.ActivityUpdatedEvent;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.repository.DestinationRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ActivityServiceImpl implements ActivityService {

    private final ActivityRepository activityRepository;
    private final DestinationRepository destinationRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ActivityServiceImpl(ActivityRepository activityRepository,
            DestinationRepository destinationRepository,
            ApplicationEventPublisher eventPublisher) {
        this.activityRepository = activityRepository;
        this.destinationRepository = destinationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public ActivityResponse create(CreateActivityRequest req, UUID actorAccountId) {
        Destination destination = validateDestinationActive(req.getDestinationId());

        Activity activity = new Activity();
        activity.setName(req.getName());
        activity.setDetail(req.getDetail());
        activity.setDestination(destination);
        activity.setStatus(ActivityStatus.ACTIVE);

        Activity saved = activityRepository.save(activity);
        eventPublisher.publishEvent(new ActivityCreatedEvent(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional
    public ActivityResponse update(UUID id, UpdateActivityRequest req, UUID actorAccountId) {
        Activity activity = getOrThrow(id);

        // Only re-validate when the destination reference actually changes —
        // an activity already linked to a now-INACTIVE destination stays editable
        // (known accepted gap, ADR-08 §Consequences), but switching to a new
        // destination requires that destination to be ACTIVE.
        if (!activity.getDestination().getId().equals(req.getDestinationId())) {
            Destination destination = validateDestinationActive(req.getDestinationId());
            activity.setDestination(destination);
        }
        activity.setName(req.getName());
        activity.setDetail(req.getDetail());

        Activity saved = activityRepository.save(activity);
        eventPublisher.publishEvent(new ActivityUpdatedEvent(saved.getId(), actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ActivityResponse findById(UUID id) {
        return toResponse(getOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActivityResponse> findAll(ActivityStatus statusFilter, UUID destinationId, String keyword) {
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;

        List<Activity> activities;
        if (destinationId != null && statusFilter != null && normalizedKeyword != null) {
            activities = activityRepository.findByDestination_IdAndStatusAndNameContainingIgnoreCaseOrderByNameAsc(
                    destinationId, statusFilter, normalizedKeyword);
        } else if (destinationId != null && statusFilter != null) {
            activities = activityRepository.findByDestination_IdAndStatusOrderByNameAsc(destinationId, statusFilter);
        } else if (destinationId != null && normalizedKeyword != null) {
            activities = activityRepository.findByDestination_IdAndNameContainingIgnoreCaseOrderByNameAsc(
                    destinationId, normalizedKeyword);
        } else if (destinationId != null) {
            activities = activityRepository.findByDestination_IdOrderByNameAsc(destinationId);
        } else if (statusFilter != null && normalizedKeyword != null) {
            activities = activityRepository.findByStatusAndNameContainingIgnoreCaseOrderByNameAsc(
                    statusFilter, normalizedKeyword);
        } else if (statusFilter != null) {
            activities = activityRepository.findByStatusOrderByNameAsc(statusFilter);
        } else if (normalizedKeyword != null) {
            activities = activityRepository.findByNameContainingIgnoreCaseOrderByNameAsc(normalizedKeyword);
        } else {
            activities = activityRepository.findAllByOrderByNameAsc();
        }
        // Activity hệ thống đón/trả (PICKUP/DROPOFF) không thuộc danh mục chọn — ẩn khỏi listing/picker.
        return activities.stream()
                .filter(a -> a.getKind() == ActivityKind.NORMAL)
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public ActivityResponse activate(UUID id, UUID actorAccountId) {
        Activity activity = getOrThrow(id);
        if (activity.getStatus() == ActivityStatus.ACTIVE) {
            throw new AppException("ACT_ALREADY_ACTIVE", "Activity is already active", HttpStatus.CONFLICT);
        }
        return changeStatus(activity, ActivityStatus.ACTIVE, actorAccountId);
    }

    @Override
    @Transactional
    public ActivityResponse deactivate(UUID id, UUID actorAccountId) {
        Activity activity = getOrThrow(id);
        if (activity.getStatus() == ActivityStatus.INACTIVE) {
            throw new AppException("ACT_ALREADY_INACTIVE", "Activity is already inactive", HttpStatus.CONFLICT);
        }
        // No reference check against Tour Package — that module enforces usability
        // when composing new itineraries (ADR-08 §Consequences).
        return changeStatus(activity, ActivityStatus.INACTIVE, actorAccountId);
    }

    /**
     * Enforces "only an ACTIVE destination may receive new activity references"
     * — the rule ADR-06 left to referencing modules (ADR-08 §Consequences,
     * reasoning-by-analogy with BR-54, not a direct BR citation).
     */
    private Destination validateDestinationActive(UUID destinationId) {
        Destination destination = destinationRepository.findById(destinationId)
                .orElseThrow(() -> new AppException("ACT_DESTINATION_NOT_FOUND",
                        "Referenced destination not found", HttpStatus.NOT_FOUND));
        if (destination.getStatus() != DestinationStatus.ACTIVE) {
            throw new AppException("ACT_DESTINATION_NOT_ACTIVE",
                    "Destination must be ACTIVE to link a new activity", HttpStatus.CONFLICT);
        }
        return destination;
    }

    private ActivityResponse changeStatus(Activity activity, ActivityStatus toStatus, UUID actorAccountId) {
        ActivityStatus fromStatus = activity.getStatus();
        activity.setStatus(toStatus);
        Activity saved = activityRepository.save(activity);
        eventPublisher.publishEvent(new ActivityStatusChangedEvent(
                saved.getId(), fromStatus, toStatus, actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    private Activity getOrThrow(UUID id) {
        return activityRepository.findById(id)
                .orElseThrow(() -> new AppException("ACT_ACTIVITY_NOT_FOUND", "Activity not found",
                        HttpStatus.NOT_FOUND));
    }

    private ActivityResponse toResponse(Activity activity) {
        return new ActivityResponse(
                activity.getId(),
                activity.getName(),
                activity.getDetail(),
                activity.getDestination().getId(),
                activity.getDestination().getName(),
                activity.getStatus(),
                activity.getCreatedAt(),
                activity.getUpdatedAt());
    }
}
