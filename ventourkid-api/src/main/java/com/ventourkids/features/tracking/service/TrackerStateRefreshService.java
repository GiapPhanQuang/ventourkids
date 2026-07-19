package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.config.TrackerStateProperties;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.entity.TrackingAlertSeverity;
import com.ventourkids.features.tracking.entity.TrackingAlertType;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.OperationTrackingPolicyRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class TrackerStateRefreshService {
    private static final Logger logger = LoggerFactory.getLogger(TrackerStateRefreshService.class);
    private final GpsDeviceRepository gpsDeviceRepository;
    private final TrackerStateProperties properties;
    private final TrackingMetricsService trackingMetricsService;
    private final TrackerAssignmentRepository assignmentRepository;
    private final TrackingAlertService alertService;
    private final TrackingRealtimeEventPublisher realtimePublisher;
    private final OperationTrackingPolicyRepository policyRepository;

    @Autowired
    public TrackerStateRefreshService(
            GpsDeviceRepository gpsDeviceRepository,
            TrackerStateProperties properties,
            TrackingMetricsService trackingMetricsService,
            TrackerAssignmentRepository assignmentRepository,
            TrackingAlertService alertService,
            TrackingRealtimeEventPublisher realtimePublisher,
            OperationTrackingPolicyRepository policyRepository) {
        this.gpsDeviceRepository = gpsDeviceRepository;
        this.properties = properties;
        this.trackingMetricsService = trackingMetricsService;
        this.assignmentRepository = assignmentRepository;
        this.alertService = alertService;
        this.realtimePublisher = realtimePublisher;
        this.policyRepository = policyRepository;
    }

    public TrackerStateRefreshService(
            GpsDeviceRepository gpsDeviceRepository,
            TrackerStateProperties properties,
            TrackingMetricsService trackingMetricsService) {
        this(gpsDeviceRepository, properties, trackingMetricsService, null, null, null, null);
    }

    @Scheduled(fixedRateString = "60000")
    @Transactional
    public void refreshDeviceStates() {
        if (policyRepository != null && assignmentRepository != null) {
            refreshWithOperationPolicies();
            return;
        }
        refreshWithDefaultThresholds();
    }

    private void refreshWithDefaultThresholds() {
        logger.debug("Running tracker state refresh job...");
        Instant now = Instant.now();
        Instant staleCutoff = now.minus(properties.getStaleThreshold());
        Instant offlineCutoff = now.minus(properties.getOfflineThreshold());

        List<GpsDevice> staleCandidates = gpsDeviceRepository.findByTrackerStateInAndLastSeenAtBefore(
                List.of(TrackerState.ACTIVE, TrackerState.LOW_BATTERY),
                staleCutoff);
        int staleTransitions = 0;
        int offlineTransitions = 0;
        for (GpsDevice device : staleCandidates) {
            if (device.getLastSeenAt() != null && device.getLastSeenAt().isBefore(offlineCutoff)) {
                device.setTrackerState(TrackerState.OFFLINE);
                emitState(device, TrackerState.OFFLINE, now);
                offlineTransitions++;
            } else {
                device.setTrackerState(TrackerState.STALE);
                emitState(device, TrackerState.STALE, now);
                staleTransitions++;
            }
        }

        List<GpsDevice> offlineCandidates = gpsDeviceRepository.findByTrackerStateInAndLastSeenAtBefore(
                List.of(TrackerState.STALE),
                offlineCutoff);
        for (GpsDevice device : offlineCandidates) {
            device.setTrackerState(TrackerState.OFFLINE);
            emitState(device, TrackerState.OFFLINE, now);
            offlineTransitions++;
        }

        gpsDeviceRepository.saveAll(staleCandidates);
        gpsDeviceRepository.saveAll(offlineCandidates);
        trackingMetricsService.trackerStateTransition(TrackerState.STALE, staleTransitions);
        trackingMetricsService.trackerStateTransition(TrackerState.OFFLINE, offlineTransitions);

        if (!staleCandidates.isEmpty() || !offlineCandidates.isEmpty()) {
            logger.info("Tracker state refresh completed. Marked {} devices in first pass and {} devices offline.",
                    staleCandidates.size(), offlineCandidates.size());
        }
    }

    private void refreshWithOperationPolicies() {
        Instant now = Instant.now();
        List<GpsDevice> changed = new ArrayList<>();
        int staleTransitions = 0;
        int offlineTransitions = 0;
        for (GpsDevice device : gpsDeviceRepository.findByTrackerStateIn(
                List.of(TrackerState.ACTIVE, TrackerState.LOW_BATTERY, TrackerState.STALE))) {
            if (device.getLastSeenAt() == null) {
                continue;
            }
            var assignment = assignmentRepository.findByDeviceAndActiveTrue(device).orElse(null);
            var policy = assignment == null
                    ? null
                    : policyRepository.findById(assignment.getOperationPlanId()).orElse(null);
            Duration staleThreshold = policy == null
                    ? properties.getStaleThreshold()
                    : Duration.ofSeconds(policy.getStaleSeconds());
            Duration offlineThreshold = policy == null
                    ? properties.getOfflineThreshold()
                    : Duration.ofSeconds(policy.getOfflineSeconds());
            TrackerState target = null;
            if (!device.getLastSeenAt().isAfter(now.minus(offlineThreshold))) {
                target = TrackerState.OFFLINE;
            } else if (!device.getLastSeenAt().isAfter(now.minus(staleThreshold))) {
                target = TrackerState.STALE;
            }
            if (target == null || target == device.getTrackerState()) {
                continue;
            }
            device.setTrackerState(target);
            emitState(device, target, now);
            changed.add(device);
            if (target == TrackerState.OFFLINE) {
                offlineTransitions++;
            }
            if (target == TrackerState.STALE) {
                staleTransitions++;
            }
        }
        if (!changed.isEmpty()) {
            gpsDeviceRepository.saveAll(changed);
        }
        trackingMetricsService.trackerStateTransition(TrackerState.STALE, staleTransitions);
        trackingMetricsService.trackerStateTransition(TrackerState.OFFLINE, offlineTransitions);
    }

    private void emitState(GpsDevice device, TrackerState state, Instant now) {
        if (assignmentRepository == null || alertService == null || realtimePublisher == null) {
            return;
        }
        assignmentRepository.findByDeviceAndActiveTrue(device).ifPresent(assignment -> {
            realtimePublisher.publish(assignment.getOperationPlanId(), "device.state.changed", Map.of(
                    "assignmentId", assignment.getId(), "state", state.name(), "changedAt", now));
            if (state == TrackerState.OFFLINE) {
                alertService.openOrUpdate(assignment.getOperationPlanId(), assignment.getId(), device.getId(),
                        TrackingAlertType.OFFLINE, TrackingAlertSeverity.WARNING,
                        "GPS device offline", "No telemetry has been received for the configured offline window.",
                        Map.of("lastMessageReceivedAt",
                                device.getLastMessageReceivedAt() != null
                                        ? device.getLastMessageReceivedAt().toString()
                                        : String.valueOf(device.getLastSeenAt())), now);
            }
        });
    }
}
