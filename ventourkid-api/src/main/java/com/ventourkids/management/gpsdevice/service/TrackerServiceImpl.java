package com.ventourkids.management.gpsdevice.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.gpsdevice.dto.ChangeTrackerStatusRequest;
import com.ventourkids.management.gpsdevice.dto.RegisterTrackerRequest;
import com.ventourkids.management.gpsdevice.dto.TrackerResponse;
import com.ventourkids.management.gpsdevice.entity.Tracker;
import com.ventourkids.management.gpsdevice.entity.TrackerStatus;
import com.ventourkids.management.gpsdevice.event.TrackerEvents;
import com.ventourkids.management.gpsdevice.repository.TrackerRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class TrackerServiceImpl implements TrackerService {

    /** Bảng transition hợp lệ (ADR-RESOURCE-04 §6.1) — cặp ngoài bảng → TRK_INVALID_STATUS_TRANSITION. */
    private static final Map<TrackerStatus, Set<TrackerStatus>> TRANSITIONS = new EnumMap<>(TrackerStatus.class);
    /** to ∈ đây → reason bắt buộc. */
    private static final Set<TrackerStatus> REASON_REQUIRED = EnumSet.of(TrackerStatus.LOST, TrackerStatus.RETIRED);

    static {
        TRANSITIONS.put(TrackerStatus.AVAILABLE, EnumSet.of(TrackerStatus.MAINTENANCE, TrackerStatus.LOST, TrackerStatus.RETIRED));
        // IN_USE: read-only — set by assignment service; admin cannot manually transition from it.
        TRANSITIONS.put(TrackerStatus.IN_USE, EnumSet.noneOf(TrackerStatus.class));
        TRANSITIONS.put(TrackerStatus.MAINTENANCE, EnumSet.of(TrackerStatus.AVAILABLE, TrackerStatus.LOST, TrackerStatus.RETIRED));
        TRANSITIONS.put(TrackerStatus.LOST, EnumSet.of(TrackerStatus.AVAILABLE, TrackerStatus.RETIRED));
        TRANSITIONS.put(TrackerStatus.RETIRED, EnumSet.noneOf(TrackerStatus.class));
    }

    private final TrackerRepository trackerRepository;
    private final ApplicationEventPublisher eventPublisher;

    public TrackerServiceImpl(TrackerRepository trackerRepository, ApplicationEventPublisher eventPublisher) {
        this.trackerRepository = trackerRepository;
        this.eventPublisher = eventPublisher;
    }

    private static String normalize(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    @Override
    @Transactional
    public TrackerResponse register(RegisterTrackerRequest req, UUID actorAccountId) {
        String code = normalize(req.getDeviceCode());
        if (trackerRepository.existsByDeviceCode(code)) {
            throw new AppException("TRK_DEVICE_CODE_DUPLICATE",
                    "A tracker with this device code already exists", HttpStatus.CONFLICT);
        }
        Tracker t = new Tracker();
        t.setDeviceCode(code);
        t.setStatus(TrackerStatus.AVAILABLE);
        Tracker saved = trackerRepository.save(t);
        eventPublisher.publishEvent(new TrackerEvents.Registered(saved.getId(), code, actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public TrackerResponse findById(UUID id) {
        return toResponse(getOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public TrackerResponse findByDeviceCode(String deviceCode) {
        return trackerRepository.findByDeviceCode(normalize(deviceCode))
                .map(this::toResponse)
                .orElseThrow(() -> new AppException("TRK_DEVICE_NOT_FOUND",
                        "Tracker not found", HttpStatus.NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TrackerResponse> findAll(TrackerStatus statusFilter, String keyword) {
        // Pattern "%...%" viết thường đã dựng sẵn ở Java — xem TourGuideProfileRepository.search.
        String kw = StringUtils.hasText(keyword) ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%" : null;
        return trackerRepository.search(statusFilter, kw).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public TrackerResponse changeStatus(UUID id, ChangeTrackerStatusRequest req, UUID actorAccountId) {
        Tracker t = getOrThrow(id);
        TrackerStatus from = t.getStatus();
        TrackerStatus to = req.getStatus();
        if (!TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw new AppException("TRK_INVALID_STATUS_TRANSITION",
                    "Invalid tracker status transition from " + from + " to " + to, HttpStatus.CONFLICT);
        }
        String reason = StringUtils.hasText(req.getReason()) ? req.getReason().trim() : null;
        if (REASON_REQUIRED.contains(to) && reason == null) {
            throw new AppException("TRK_REASON_REQUIRED",
                    "A reason is required when marking a tracker as LOST or RETIRED", HttpStatus.BAD_REQUEST);
        }
        t.setStatus(to);
        Tracker saved = trackerRepository.save(t);
        eventPublisher.publishEvent(new TrackerEvents.StatusChanged(
                saved.getId(), from.name(), to.name(), reason, actorAccountId, Instant.now()));
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void markInUseForAssignment(UUID deviceId) {
        Tracker t = getOrThrow(deviceId);
        TrackerStatus from = t.getStatus();
        if (from == TrackerStatus.IN_USE) {
            return;
        }
        if (from != TrackerStatus.AVAILABLE) {
            throw new AppException("TRK_DEVICE_NOT_AVAILABLE",
                    "Cannot assign tracker in status " + from, HttpStatus.UNPROCESSABLE_ENTITY);
        }
        t.setStatus(TrackerStatus.IN_USE);
        Tracker saved = trackerRepository.save(t);
        eventPublisher.publishEvent(new TrackerEvents.StatusChanged(
                saved.getId(), from.name(), TrackerStatus.IN_USE.name(),
                "ASSIGNMENT_ACTIVATED", null, Instant.now()));
    }

    @Override
    @Transactional
    public void markAvailableAfterRelease(UUID deviceId) {
        Tracker t = trackerRepository.findById(deviceId).orElse(null);
        if (t == null || t.getStatus() != TrackerStatus.IN_USE) {
            return;
        }
        TrackerStatus from = t.getStatus();
        t.setStatus(TrackerStatus.AVAILABLE);
        Tracker saved = trackerRepository.save(t);
        eventPublisher.publishEvent(new TrackerEvents.StatusChanged(
                saved.getId(), from.name(), TrackerStatus.AVAILABLE.name(),
                "ASSIGNMENT_RELEASED", null, Instant.now()));
    }

    private Tracker getOrThrow(UUID id) {
        return trackerRepository.findById(id)
                .orElseThrow(() -> new AppException("TRK_DEVICE_NOT_FOUND",
                        "Tracker not found", HttpStatus.NOT_FOUND));
    }

    private TrackerResponse toResponse(Tracker t) {
        return new TrackerResponse(t.getId(), t.getDeviceCode(), t.getStatus(), t.getCreatedAt(), t.getUpdatedAt());
    }
}
