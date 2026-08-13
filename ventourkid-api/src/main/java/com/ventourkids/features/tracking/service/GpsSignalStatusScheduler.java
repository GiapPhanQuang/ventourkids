package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Component
public class GpsSignalStatusScheduler {
    private final GpsDeviceRepository repository;
    private final DeviceOfflineNotificationService offlineNotificationService;

    public GpsSignalStatusScheduler(
            GpsDeviceRepository repository,
            DeviceOfflineNotificationService offlineNotificationService) {
        this.repository = repository;
        this.offlineNotificationService = offlineNotificationService;
    }

    @Scheduled(fixedDelayString = "${ventourkids.tracking.signal-status.refresh-delay:60000}")
    @Transactional
    public void refresh() {
        Instant now = Instant.now();
        for (GpsDevice device : repository.findAll()) {
            String next = "RETIRED".equals(device.getDeviceStatus()) || device.getLastSeenAt() == null ? "UNKNOWN"
                    : Duration.between(device.getLastSeenAt(), now).toMinutes() <= 2 ? "ONLINE"
                    : Duration.between(device.getLastSeenAt(), now).toMinutes() <= 10 ? "STALE" : "OFFLINE";
            String previous = device.getSignalStatus();
            if (!next.equals(previous)) {
                device.setSignalStatus(next);
                if ("OFFLINE".equals(next)) {
                    offlineNotificationService.notifyAssignedDeviceOffline(device);
                }
            }
        }
    }
}
