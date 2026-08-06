package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.DeviceDto.AssignTrackerRequest;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.management.gpsdevice.dto.TrackerResponse;
import com.ventourkids.management.gpsdevice.entity.TrackerStatus;
import com.ventourkids.management.gpsdevice.service.TrackerService;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackerAssignmentServiceTest {

    @Mock
    private TrackerAssignmentRepository trackerAssignmentRepository;
    @Mock
    private GpsDeviceRepository gpsDeviceRepository;
    @Mock
    private TrackerService trackerService;
    @Mock
    private OperationVehicleRepository operationVehicleRepository;

    private TrackerAssignmentService service;

    private static final UUID ACTOR = UUID.randomUUID();
    private static final UUID PLAN_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();
    private static final UUID DEVICE_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new TrackerAssignmentService(
                trackerAssignmentRepository,
                gpsDeviceRepository,
                trackerService,
                operationVehicleRepository);
    }

    @Test
    void assignSelectedStudent_whenDeviceInUse_rejectsWithoutStealingVehicleAssignment() {
        GpsDevice device = device("VTK-GPS-03", "IN_USE");
        when(gpsDeviceRepository.findByDeviceCode("VTK-GPS-03")).thenReturn(Optional.of(device));
        when(trackerService.findById(DEVICE_ID)).thenReturn(
                new TrackerResponse(DEVICE_ID, "VTK-GPS-03", TrackerStatus.IN_USE, Instant.now(), Instant.now()));

        AssignTrackerRequest request = AssignTrackerRequest.builder()
                .deviceCode("VTK-GPS-03")
                .operationPlanId(PLAN_ID)
                .targetType("SELECTED_STUDENT")
                .rosterStudentId(STUDENT_ID)
                .targetId(STUDENT_ID)
                .selectedTrackerReason("Medical supervision")
                .schoolConfirmedAuthorization(true)
                .build();

        assertThatThrownBy(() -> service.assignTracker(request, ACTOR))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("IN_USE");

        verify(trackerAssignmentRepository, never()).deactivateActiveByDeviceId(any(), any());
        verify(trackerAssignmentRepository, never()).saveAndFlush(any());
    }

    @Test
    void assignSelectedStudent_whenReservedOnVehicleInPlan_rejects() {
        GpsDevice device = device("VTK-GPS-05", "AVAILABLE");
        when(gpsDeviceRepository.findByDeviceCode("VTK-GPS-05")).thenReturn(Optional.of(device));
        when(trackerService.findById(DEVICE_ID)).thenReturn(
                new TrackerResponse(DEVICE_ID, "VTK-GPS-05", TrackerStatus.AVAILABLE, Instant.now(), Instant.now()));
        when(trackerAssignmentRepository.findByDeviceIdAndActiveTrue(DEVICE_ID)).thenReturn(Optional.empty());
        when(operationVehicleRepository.existsByOperationPlanIdAndTrackerDeviceCodeIgnoreCase(PLAN_ID, "VTK-GPS-05"))
                .thenReturn(true);

        AssignTrackerRequest request = AssignTrackerRequest.builder()
                .deviceCode("VTK-GPS-05")
                .operationPlanId(PLAN_ID)
                .targetType("SELECTED_STUDENT")
                .rosterStudentId(STUDENT_ID)
                .targetId(STUDENT_ID)
                .selectedTrackerReason("Medical supervision")
                .schoolConfirmedAuthorization(true)
                .build();

        assertThatThrownBy(() -> service.assignTracker(request, ACTOR))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("reserved for a vehicle");

        verify(trackerAssignmentRepository, never()).deactivateActiveByDeviceId(any(), any());
        verify(trackerAssignmentRepository, never()).saveAndFlush(any());
    }

    @Test
    void assignSelectedStudent_whenAvailable_createsAssignment() {
        GpsDevice device = device("VTK-GPS-07", "AVAILABLE");
        when(gpsDeviceRepository.findByDeviceCode("VTK-GPS-07")).thenReturn(Optional.of(device));
        when(trackerService.findById(DEVICE_ID)).thenReturn(
                new TrackerResponse(DEVICE_ID, "VTK-GPS-07", TrackerStatus.AVAILABLE, Instant.now(), Instant.now()));
        when(trackerAssignmentRepository.findByDeviceIdAndActiveTrue(DEVICE_ID)).thenReturn(Optional.empty());
        when(operationVehicleRepository.existsByOperationPlanIdAndTrackerDeviceCodeIgnoreCase(PLAN_ID, "VTK-GPS-07"))
                .thenReturn(false);
        when(trackerAssignmentRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            TrackerAssignment saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        AssignTrackerRequest request = AssignTrackerRequest.builder()
                .deviceCode("VTK-GPS-07")
                .operationPlanId(PLAN_ID)
                .targetType("SELECTED_STUDENT")
                .rosterStudentId(STUDENT_ID)
                .targetId(STUDENT_ID)
                .selectedTrackerReason("Medical supervision")
                .schoolConfirmedAuthorization(true)
                .build();

        var response = service.assignTracker(request, ACTOR);

        assertThat(response.getDeviceCode()).isEqualTo("VTK-GPS-07");
        assertThat(response.getTargetType()).isEqualTo("SELECTED_STUDENT");
        verify(trackerAssignmentRepository, never()).deactivateActiveByDeviceId(any(), any());
        verify(trackerService).markInUseForAssignment(DEVICE_ID);

        ArgumentCaptor<TrackerAssignment> captor = ArgumentCaptor.forClass(TrackerAssignment.class);
        verify(trackerAssignmentRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getRosterStudentId()).isEqualTo(STUDENT_ID);
        assertThat(captor.getValue().isActive()).isTrue();
    }

    private static GpsDevice device(String code, String status) {
        GpsDevice device = new GpsDevice();
        device.setId(DEVICE_ID);
        device.setDeviceCode(code);
        device.setDeviceStatus(status);
        device.setCredentialRef("CR-test");
        device.setCredentialStatus("ACTIVE");
        device.setProvisioningStatus("READY");
        return device;
    }
}
