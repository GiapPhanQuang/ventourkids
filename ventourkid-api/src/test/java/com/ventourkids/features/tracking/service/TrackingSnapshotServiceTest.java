package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.TrackingContractDto.TrackerLocationView;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link TrackingSnapshotService#locationForAssignment} — dựng view vị trí từ
 * lastLocation JSON + thông tin thiết bị/xe.
 */
@ExtendWith(MockitoExtension.class)
class TrackingSnapshotServiceTest {

    @Mock private TrackerAssignmentRepository trackerAssignmentRepository;
    @Mock private GpsDeviceRepository gpsDeviceRepository;
    @Mock private ActivityRepository activityRepository;
    @Mock private OperationCheckpointRepository operationCheckpointRepository;
    @Mock private OperationVehicleRepository operationVehicleRepository;
    @Mock private TrackingAlertRepository trackingAlertRepository;
    @Mock private BookingRosterStudentRepository bookingRosterStudentRepository;
    @Mock private StudentVehicleLocationProxyService studentVehicleLocationProxyService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private TrackingSnapshotService service;

    private final UUID assignmentId = UUID.randomUUID();
    private final UUID deviceId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new TrackingSnapshotService(trackerAssignmentRepository, gpsDeviceRepository, activityRepository,
                operationCheckpointRepository, operationVehicleRepository, trackingAlertRepository,
                bookingRosterStudentRepository, studentVehicleLocationProxyService, objectMapper);
        // Default: no student->vehicle proxying, so the snapshot uses the device's own location (original behaviour).
        lenient().when(studentVehicleLocationProxyService.resolveWithContext(any(), any()))
                .thenReturn(StudentVehicleLocationProxyService.ProxyDecision.device());
    }

    private TrackerAssignment assignment(String lastLocation, UUID vehicleId) {
        return TrackerAssignment.builder()
                .id(assignmentId).deviceId(deviceId).targetType("VEHICLE")
                .operationVehicleId(vehicleId).lastLocation(lastLocation).build();
    }

    @Test
    void locationForAssignment_notFound_throws() {
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.locationForAssignment(assignmentId));
    }

    @Test
    void locationForAssignment_parsesLastLocationJson() {
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.of(assignment(
                "{\"latitude\":10.5,\"longitude\":106.6,\"batteryLevel\":80,\"recordedAt\":\"2026-08-01T08:00:00Z\"}",
                null)));
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.of(
                GpsDevice.builder().id(deviceId).deviceCode("DEV-1").signalStatus("GOOD").build()));

        TrackerLocationView view = service.locationForAssignment(assignmentId);

        assertThat(view.getLatitude()).isEqualByComparingTo("10.5");
        assertThat(view.getLongitude()).isEqualByComparingTo("106.6");
        assertThat(view.getBatteryLevel()).isEqualTo(80);
        assertThat(view.getDeviceCode()).isEqualTo("DEV-1");
        assertThat(view.getSignalStatus()).isEqualTo("GOOD");
    }

    @Test
    void locationForAssignment_nullLastLocation_fallsBackToDeviceBattery() {
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.of(assignment(null, null)));
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.of(
                GpsDevice.builder().id(deviceId).deviceCode("DEV-2").batteryLevel(55).build()));

        TrackerLocationView view = service.locationForAssignment(assignmentId);

        assertThat(view.getLatitude()).isNull();
        assertThat(view.getBatteryLevel()).isEqualTo(55); // fallback từ device
    }

    @Test
    void locationForAssignment_withVehicle_usesPlateLabel() {
        UUID vehicleId = UUID.randomUUID();
        when(trackerAssignmentRepository.findById(assignmentId)).thenReturn(Optional.of(assignment(null, vehicleId)));
        when(gpsDeviceRepository.findById(deviceId)).thenReturn(Optional.of(
                GpsDevice.builder().id(deviceId).deviceCode("DEV-3").build()));
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setPlateNumber("51A-12345");
        when(operationVehicleRepository.findAllById(any())).thenReturn(java.util.List.of(vehicle));

        TrackerLocationView view = service.locationForAssignment(assignmentId);

        assertThat(view.getVehicleLabel()).isEqualTo("51A-12345");
    }
}
