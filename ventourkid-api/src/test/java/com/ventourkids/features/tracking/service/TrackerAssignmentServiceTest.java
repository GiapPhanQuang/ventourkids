package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.DeviceDto.AssignTrackerRequest;
import com.ventourkids.features.tracking.dto.DeviceDto.TrackerAssignmentResponse;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.management.gpsdevice.service.TrackerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link TrackerAssignmentService} — gán/huỷ gán tracker vào xe/học sinh:
 * validate target, chặn gán trùng, giải phóng registry rồi mới insert.
 */
@ExtendWith(MockitoExtension.class)
class TrackerAssignmentServiceTest {

    @Mock
    private TrackerAssignmentRepository trackerAssignmentRepository;
    @Mock
    private GpsDeviceRepository gpsDeviceRepository;
    @Mock
    private TrackerService trackerService;

    private TrackerAssignmentService service;

    private final UUID deviceId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID rosterId = UUID.randomUUID();
    private final UUID planId = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new TrackerAssignmentService(
                trackerAssignmentRepository, gpsDeviceRepository, trackerService);
    }

    private GpsDevice availableDevice() {
        GpsDevice device = new GpsDevice();
        device.setId(deviceId);
        device.setDeviceCode("GPS-1");
        device.setDeviceStatus("AVAILABLE");
        return device;
    }

    @Test
    void assignRequiresDeviceIdOrCode() {
        AssignTrackerRequest req = AssignTrackerRequest.builder()
                .targetType("VEHICLE")
                .operationVehicleId(vehicleId)
                .build();

        assertThatThrownBy(() -> service.assignTracker(req, actor))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("deviceId or deviceCode");
    }

    @Test
    void assignThrowsWhenDeviceNotFound() {
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.empty());
        AssignTrackerRequest req = AssignTrackerRequest.builder()
                .deviceId(deviceId)
                .targetType("VEHICLE")
                .operationVehicleId(vehicleId)
                .build();

        assertThatThrownBy(() -> service.assignTracker(req, actor))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Device not found");
    }

    @Test
    void assignRejectsVehicleTargetWithRosterStudent() {
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.of(availableDevice()));
        AssignTrackerRequest req = AssignTrackerRequest.builder()
                .deviceId(deviceId)
                .targetType("VEHICLE")
                .operationVehicleId(vehicleId)
                .rosterStudentId(rosterId)
                .build();

        assertThatThrownBy(() -> service.assignTracker(req, actor))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("VEHICLE requires");
        verify(trackerAssignmentRepository, never()).saveAndFlush(any());
    }

    @Test
    void assignRejectsUnknownTargetType() {
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.of(availableDevice()));
        AssignTrackerRequest req = AssignTrackerRequest.builder()
                .deviceId(deviceId)
                .targetType("SOMETHING")
                .build();

        assertThatThrownBy(() -> service.assignTracker(req, actor))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported targetType");
    }

    @Test
    void assignRejectsVehicleAlreadyAssigned() {
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.of(availableDevice()));
        when(trackerAssignmentRepository.findByOperationVehicleIdAndActiveTrue(vehicleId))
                .thenReturn(List.of(new TrackerAssignment()));
        AssignTrackerRequest req = AssignTrackerRequest.builder()
                .deviceId(deviceId)
                .targetType("VEHICLE")
                .operationVehicleId(vehicleId)
                .build();

        assertThatThrownBy(() -> service.assignTracker(req, actor))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Vehicle already has an active tracker");
    }

    @Test
    void assignSelectedStudentRequiresReasonAndAuthorization() {
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.of(availableDevice()));
        when(trackerAssignmentRepository.findByRosterStudentIdAndActiveTrue(rosterId))
                .thenReturn(Optional.empty());
        AssignTrackerRequest req = AssignTrackerRequest.builder()
                .deviceId(deviceId)
                .targetType("SELECTED_STUDENT")
                .rosterStudentId(rosterId)
                .operationPlanId(planId)
                .build();

        assertThatThrownBy(() -> service.assignTracker(req, actor))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("selectedTrackerReason");
    }

    @Test
    void assignVehicleHappyPathProvisionsAndMarksInUse() {
        GpsDevice device = availableDevice();
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.of(device));
        when(trackerAssignmentRepository.findByOperationVehicleIdAndActiveTrue(vehicleId))
                .thenReturn(List.of());
        // Registry read misses -> fall back to gps_devices.device_status = AVAILABLE
        when(trackerService.findById(deviceId))
                .thenThrow(new AppException("TRK-404", "not mirrored", HttpStatus.NOT_FOUND));
        when(trackerAssignmentRepository.saveAndFlush(any(TrackerAssignment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AssignTrackerRequest req = AssignTrackerRequest.builder()
                .deviceId(deviceId)
                .operationPlanId(planId)
                .targetType("VEHICLE")
                .operationVehicleId(vehicleId)
                .build();

        TrackerAssignmentResponse response = service.assignTracker(req, actor);

        assertThat(response.getDeviceCode()).isEqualTo("GPS-1");
        assertThat(response.getTargetType()).isEqualTo("VEHICLE");
        assertThat(response.getOperationVehicleId()).isEqualTo(vehicleId);
        assertThat(response.isActive()).isTrue();
        verify(trackerAssignmentRepository).deactivateActiveByDeviceId(eq(deviceId), any());
        verify(trackerService).markAvailableAfterRelease(deviceId);
        verify(trackerService).markInUseForAssignment(deviceId);
        verify(trackerAssignmentRepository).saveAndFlush(any(TrackerAssignment.class));
    }

    @Test
    void unassignReleasesDeviceWhenNoOtherActiveAssignment() {
        UUID assignmentId = UUID.randomUUID();
        TrackerAssignment assignment = TrackerAssignment.builder()
                .deviceId(deviceId)
                .active(true)
                .build();
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.of(assignment));
        when(trackerAssignmentRepository.findByDeviceIdAndActiveTrue(deviceId)).thenReturn(Optional.empty());

        service.unassignTracker(assignmentId);

        assertThat(assignment.isActive()).isFalse();
        verify(trackerAssignmentRepository).save(assignment);
        verify(trackerService).markAvailableAfterRelease(deviceId);
    }

    @Test
    void unassignThrowsWhenAssignmentMissing() {
        UUID assignmentId = UUID.randomUUID();
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.unassignTracker(assignmentId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Assignment not found");
    }
}
