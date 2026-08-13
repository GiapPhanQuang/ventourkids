package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GpsSignalStatusSchedulerTest {

    @Mock private GpsDeviceRepository repository;
    @Mock private DeviceOfflineNotificationService offlineNotificationService;
    @InjectMocks private GpsSignalStatusScheduler scheduler;

    @Test
    void refresh_notifiesOnlyWhenAnAssignedDeviceTransitionsToOffline() {
        GpsDevice device = GpsDevice.builder()
                .deviceCode("GPS-VEHICLE-01")
                .credentialRef("credential")
                .signalStatus("STALE")
                .deviceStatus("AVAILABLE")
                .lastSeenAt(Instant.now().minusSeconds(11 * 60))
                .build();
        when(repository.findAll()).thenReturn(List.of(device));

        scheduler.refresh();

        verify(offlineNotificationService).notifyAssignedDeviceOffline(device);
    }

    @Test
    void refresh_doesNotRepeatAnOfflineNotification() {
        GpsDevice device = GpsDevice.builder()
                .deviceCode("GPS-VEHICLE-01")
                .credentialRef("credential")
                .signalStatus("OFFLINE")
                .deviceStatus("AVAILABLE")
                .lastSeenAt(Instant.now().minusSeconds(11 * 60))
                .build();
        when(repository.findAll()).thenReturn(List.of(device));

        scheduler.refresh();

        verify(offlineNotificationService, never()).notifyAssignedDeviceOffline(device);
    }
}
