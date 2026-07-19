package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TrackerAssignmentServiceTest {
    private TrackerAssignmentService service;
    private TrackerAssignmentRepository repository;

    @BeforeEach
    void setUp() {
        repository = mock(TrackerAssignmentRepository.class);
        QrDeviceValidationService qrService = mock(QrDeviceValidationService.class);
        GpsDevice device = new GpsDevice();
        device.setDeviceCode("VTK-GPS-TEST-001");
        device.setCredentialRef("credential-ref-test");
        device.setCredentialStatus(DeviceCredentialStatus.ACTIVE);
        when(qrService.validateActiveDeviceCode("VTK-GPS-TEST-001")).thenReturn(device);
        when(repository.findByTargetTypeAndTargetIdAndActiveTrue(any(), any())).thenReturn(Optional.empty());
        when(repository.save(any(TrackerAssignment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service = new TrackerAssignmentService(repository, qrService, mock(TrackingAuditPersistenceService.class));
    }

    @Test
    void assignsVehicleTrackerAndRejectsGroupTarget() {
        TrackerAssignment assignment = service.assignVehicleTracker(
                "VTK-GPS-TEST-001",
                UUID.randomUUID(),
                UUID.randomUUID());
        assertThat(assignment.getTargetType()).isEqualTo(AssignmentTargetType.VEHICLE);

        assertThatThrownBy(() -> service.assign(
                "VTK-GPS-TEST-001",
                AssignmentTargetType.GROUP,
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                false))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_TELEMETRY_VALIDATION_FAILED");
    }

    @Test
    void selectedTrackerRequiresReasonAndSchoolAuthorization() {
        assertThatThrownBy(() -> service.prepareSelectedStudentTracker(
                "VTK-GPS-TEST-001",
                UUID.randomUUID(),
                UUID.randomUUID(),
                "",
                true))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_SELECTED_TRACKER_REASON_REQUIRED");

        assertThatThrownBy(() -> service.prepareSelectedStudentTracker(
                "VTK-GPS-TEST-001",
                UUID.randomUUID(),
                UUID.randomUUID(),
                "high supervision",
                false))
                .isInstanceOf(AppException.class)
                .extracting("code")
                .isEqualTo("TRK_SELECTED_TRACKER_AUTHORIZATION_REQUIRED");
    }
}
