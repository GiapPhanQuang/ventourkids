package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.config.TrackerStateProperties;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class TrackerStateRefreshService {
    private static final Logger logger = LoggerFactory.getLogger(TrackerStateRefreshService.class);
    private final GpsDeviceRepository gpsDeviceRepository;
    private final TrackerStateProperties properties;
    private final TrackingMetricsService trackingMetricsService;

    public TrackerStateRefreshService(
            GpsDeviceRepository gpsDeviceRepository,
            TrackerStateProperties properties,
            TrackingMetricsService trackingMetricsService) {
        this.gpsDeviceRepository = gpsDeviceRepository;
        this.properties = properties;
        this.trackingMetricsService = trackingMetricsService;
    }

    @Scheduled(fixedRateString = "60000") // Run every minute
    @Transactional
    public void refreshDeviceStates() {
        logger.debug("Running tracker state refresh job...");
        Instant now = Instant.now();
        Instant staleCutoff = now.minus(properties.getStaleThreshold());
        Instant offlineCutoff = now.minus(properties.getOfflineThreshold());

        // First transition to STALE
        List<GpsDevice> staleCandidates = gpsDeviceRepository.findByTrackerStateInAndLastSeenAtBefore(
                List.of(TrackerState.ACTIVE, TrackerState.LOW_BATTERY),
                staleCutoff
        );
        int staleTransitions = 0;
        int offlineTransitions = 0;
        for (GpsDevice device : staleCandidates) {
            if (device.getLastSeenAt() != null && device.getLastSeenAt().isBefore(offlineCutoff)) {
                device.setTrackerState(TrackerState.OFFLINE);
                offlineTransitions++;
            } else {
                device.setTrackerState(TrackerState.STALE);
                staleTransitions++;
            }
        }
        
        // Then transition existing STALE devices to OFFLINE if they've been stale for too long
        List<GpsDevice> offlineCandidates = gpsDeviceRepository.findByTrackerStateInAndLastSeenAtBefore(
                List.of(TrackerState.STALE),
                offlineCutoff
        );
        for (GpsDevice device : offlineCandidates) {
            device.setTrackerState(TrackerState.OFFLINE);
            offlineTransitions++;
        }

        gpsDeviceRepository.saveAll(staleCandidates);
        gpsDeviceRepository.saveAll(offlineCandidates);
        trackingMetricsService.trackerStateTransition(TrackerState.STALE, staleTransitions);
        trackingMetricsService.trackerStateTransition(TrackerState.OFFLINE, offlineTransitions);
        
        if (!staleCandidates.isEmpty() || !offlineCandidates.isEmpty()) {
            logger.info("Tracker state refresh completed. Marked {} devices as STALE/OFFLINE (first pass) and {} devices as OFFLINE (second pass).", 
                    staleCandidates.size(), offlineCandidates.size());
        }
    }
}
