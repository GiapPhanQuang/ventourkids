package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.DeviceDto.ReplaceTrackerRequest;
import com.ventourkids.features.tracking.dto.DeviceDto.TrackerAssignmentResponse;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link TrackerReplacementService} — thay tracker: retire xe cũ, chuyển state sang thiết bị mới.
 */
@ExtendWith(MockitoExtension.class)
class TrackerReplacementServiceTest {

    @Mock
    private TrackerAssignmentRepository trackerAssignmentRepository;
    @Mock
    private GpsDeviceRepository gpsDeviceRepository;
    @Mock
    private DeviceQrCodeService qrCodeService;

    private TrackerReplacementService service;

    private final UUID actor = UUID.randomUUID();
    private final UUID assignmentId = UUID.randomUUID();
    private final UUID oldDeviceId = UUID.randomUUID();
    private final UUID newDeviceId = UUID.randomUUID();
    private final UUID planId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new TrackerReplacementService(trackerAssignmentRepository, gpsDeviceRepository, qrCodeService);
    }

    private TrackerAssignment oldAssignment() {
        return TrackerAssignment.builder()
                .id(assignmentId).deviceId(oldDeviceId).operationPlanId(planId)
                .active(true).replaced(false).lastLocation("{\"lat\":10}").build();
    }

    private GpsDevice device(UUID id, String code, String status) {
        return GpsDevice.builder().id(id).deviceCode(code).deviceStatus(status).build();
    }

    @Test
    void replaceTracker_assignmentNotFound_throws() {
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.empty());
        ReplaceTrackerRequest req = ReplaceTrackerRequest.builder()
                .currentAssignmentId(assignmentId).newDeviceId(newDeviceId).build();

        assertThrows(IllegalArgumentException.class, () -> service.replaceTracker(req, actor));
    }

    @Test
    void replaceTracker_noDeviceNorQr_throws() {
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.of(oldAssignment()));
        ReplaceTrackerRequest req = ReplaceTrackerRequest.builder().currentAssignmentId(assignmentId).build();

        assertThrows(IllegalArgumentException.class, () -> service.replaceTracker(req, actor));
    }

    @Test
    void replaceTracker_invalidQr_throws() {
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.of(oldAssignment()));
        when(qrCodeService.parseAndValidateQrToken("bad")).thenReturn(Optional.empty());
        ReplaceTrackerRequest req = ReplaceTrackerRequest.builder()
                .currentAssignmentId(assignmentId).qrCodeToken("bad").build();

        assertThrows(IllegalArgumentException.class, () -> service.replaceTracker(req, actor));
    }

    @Test
    void replaceTracker_newDeviceNotFound_throws() {
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.of(oldAssignment()));
        when(gpsDeviceRepository.findById(newDeviceId)).thenReturn(Optional.empty());
        ReplaceTrackerRequest req = ReplaceTrackerRequest.builder()
                .currentAssignmentId(assignmentId).newDeviceId(newDeviceId).build();

        assertThrows(IllegalArgumentException.class, () -> service.replaceTracker(req, actor));
    }

    @Test
    void replaceTracker_success_retiresOldActivatesNewCarriesState() {
        TrackerAssignment old = oldAssignment();
        GpsDevice newDevice = device(newDeviceId, "DEV-NEW", "AVAILABLE");
        GpsDevice oldDevice = device(oldDeviceId, "DEV-OLD", "AVAILABLE");
        UUID newAssignmentId = UUID.randomUUID();

        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.of(old));
        when(gpsDeviceRepository.findById(newDeviceId)).thenReturn(Optional.of(newDevice));
        when(gpsDeviceRepository.findById(oldDeviceId)).thenReturn(Optional.of(oldDevice));
        when(trackerAssignmentRepository.saveAndFlush(any(TrackerAssignment.class))).thenAnswer(inv -> {
            TrackerAssignment a = inv.getArgument(0);
            a.setId(newAssignmentId);
            return a;
        });

        ReplaceTrackerRequest req = ReplaceTrackerRequest.builder()
                .currentAssignmentId(assignmentId).newDeviceId(newDeviceId).replacementReason("hỏng").build();

        TrackerAssignmentResponse resp = service.replaceTracker(req, actor);

        assertThat(resp.getAssignmentId()).isEqualTo(newAssignmentId);
        assertThat(resp.getDeviceId()).isEqualTo(newDeviceId);
        assertThat(resp.getDeviceCode()).isEqualTo("DEV-NEW");
        assertThat(resp.getLastLocationJson()).isEqualTo("{\"lat\":10}"); // carry-over
        assertThat(old.isActive()).isFalse();
        assertThat(old.isReplaced()).isTrue();
        assertThat(oldDevice.getDeviceStatus()).isEqualTo("RETIRED");
        assertThat(newDevice.getDeviceStatus()).isEqualTo("AVAILABLE");
    }

    @Test
    void previewReplacement_compatibleWhenNewDeviceUsable() {
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.of(oldAssignment()));
        when(gpsDeviceRepository.findById(newDeviceId))
                .thenReturn(Optional.of(device(newDeviceId, "DEV-NEW", "AVAILABLE")));
        when(gpsDeviceRepository.findById(oldDeviceId))
                .thenReturn(Optional.of(device(oldDeviceId, "DEV-OLD", "AVAILABLE")));
        ReplaceTrackerRequest req = ReplaceTrackerRequest.builder()
                .currentAssignmentId(assignmentId).newDeviceId(newDeviceId).build();

        Map<String, Object> preview = service.previewReplacement(req);

        assertThat(preview.get("newDeviceCode")).isEqualTo("DEV-NEW");
        assertThat(preview.get("compatible")).isEqualTo(true);
    }

    @Test
    void previewReplacement_incompatibleWhenNewDeviceRetired() {
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.of(oldAssignment()));
        when(gpsDeviceRepository.findById(newDeviceId))
                .thenReturn(Optional.of(device(newDeviceId, "DEV-NEW", "RETIRED")));
        when(gpsDeviceRepository.findById(oldDeviceId))
                .thenReturn(Optional.of(device(oldDeviceId, "DEV-OLD", "AVAILABLE")));
        ReplaceTrackerRequest req = ReplaceTrackerRequest.builder()
                .currentAssignmentId(assignmentId).newDeviceId(newDeviceId).build();

        assertThat(service.previewReplacement(req).get("compatible")).isEqualTo(false);
    }
}
