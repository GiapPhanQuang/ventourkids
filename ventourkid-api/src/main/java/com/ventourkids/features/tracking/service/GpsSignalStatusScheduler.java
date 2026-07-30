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
    public GpsSignalStatusScheduler(GpsDeviceRepository repository) { this.repository = repository; }

    @Scheduled(fixedDelayString = "${ventourkids.tracking.signal-status.refresh-delay:60000}")
    @Transactional
    public void refresh() {
        Instant now = Instant.now();
        for (GpsDevice device : repository.findAll()) {
            String next = "RETIRED".equals(device.getDeviceStatus()) || device.getLastSeenAt() == null ? "UNKNOWN"
                    : Duration.between(device.getLastSeenAt(), now).toMinutes() <= 2 ? "ONLINE"
                    : Duration.between(device.getLastSeenAt(), now).toMinutes() <= 10 ? "STALE" : "OFFLINE";
            if (!next.equals(device.getSignalStatus())) device.setSignalStatus(next);
        }
    }
}
