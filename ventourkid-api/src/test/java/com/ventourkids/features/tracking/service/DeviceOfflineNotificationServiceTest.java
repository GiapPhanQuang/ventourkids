package com.ventourkids.features.tracking.service;

import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeviceOfflineNotificationServiceTest {

    private static final UUID DEVICE_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID PLAN_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID VEHICLE_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID OPERATOR_ID = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
    private static final UUID GUIDE_ID = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");

    @Mock private TrackerAssignmentRepository assignmentRepository;
    @Mock private OperationVehicleRepository vehicleRepository;
    @Mock private OperationVehicleRosterRepository vehicleRosterRepository;
    @Mock private BookingRosterStudentRepository studentRepository;
    @Mock private BookingRosterAccompanyingRepository accompanyingRepository;
    @Mock private NotificationRecipientResolver recipientResolver;
    @Mock private GuideNotificationRecipientResolver guideRecipientResolver;
    @Mock private NotificationService notificationService;
    @InjectMocks private DeviceOfflineNotificationService service;

    @Test
    void notifiesTheResponsibleGuideAndOperationsWithVehicleAndDriverDetails() {
        TrackerAssignment assignment = assignment("VEHICLE", null, VEHICLE_ID);
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setExternalLabel("Xe số 02");
        vehicle.setPlateNumber("29B-123.45");
        vehicle.setDriverName("Nguyễn Văn A");
        vehicle.setDriverPhone("0901234567");
        when(assignmentRepository.findByDeviceIdAndActiveTrue(DEVICE_ID)).thenReturn(Optional.of(assignment));
        when(vehicleRepository.findById(VEHICLE_ID)).thenReturn(Optional.of(vehicle));
        when(recipientResolver.findActiveAccountIdsByRoleTypes(any())).thenReturn(Set.of(OPERATOR_ID));
        when(guideRecipientResolver.findAssignedGuideAccountIdsForVehicle(VEHICLE_ID)).thenReturn(Set.of(GUIDE_ID));

        service.notifyAssignedDeviceOffline(device());

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        @SuppressWarnings("unchecked") ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
        verify(notificationService).createInApp(eq(NotificationType.TRACKER_ALERT), eq(NotificationPriority.HIGH),
                eq(NotificationCategory.SAFETY), eq("Thiết bị GPS xe mất kết nối"), body.capture(),
                eq(assignment.getId()), eq("DEVICE_OFFLINE"), payload.capture(), eq("tracking.device-offline"),
                eq(Set.of(OPERATOR_ID, GUIDE_ID)));
        assertThat(body.getValue()).contains("Xe số 02", "29B-123.45", "Nguyễn Văn A", "0901234567");
        assertThat(payload.getValue()).containsEntry("targetType", "VEHICLE").containsEntry("driverPhone", "0901234567");
    }

    @Test
    void studentTrackerNotificationIncludesStudentClassAndAssignedVehicleTeacher() {
        UUID studentId = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");
        TrackerAssignment assignment = assignment("SELECTED_STUDENT", studentId, null);
        BookingRosterStudent student = org.mockito.Mockito.mock(BookingRosterStudent.class);
        OperationVehicleRoster vehicleRoster = new OperationVehicleRoster(PLAN_ID, VEHICLE_ID, studentId, OPERATOR_ID);
        com.ventourkids.features.roster.entity.BookingRosterAccompanying teacher =
                org.mockito.Mockito.mock(com.ventourkids.features.roster.entity.BookingRosterAccompanying.class);
        when(assignmentRepository.findByDeviceIdAndActiveTrue(DEVICE_ID)).thenReturn(Optional.of(assignment));
        when(vehicleRosterRepository.findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(PLAN_ID, studentId))
                .thenReturn(Optional.of(vehicleRoster));
        when(studentRepository.findById(studentId)).thenReturn(Optional.of(student));
        when(student.getFullName()).thenReturn("Trần Minh B");
        when(student.getClassName()).thenReturn("5A1");
        when(accompanyingRepository.findByOperationVehicleIdAndParticipantRoleAndRosterStatus(any(), any(), any()))
                .thenReturn(java.util.List.of(teacher));
        when(teacher.getFullName()).thenReturn("Cô Lê C");
        when(teacher.getPhone()).thenReturn("0987654321");
        when(recipientResolver.findActiveAccountIdsByRoleTypes(any())).thenReturn(Set.of(OPERATOR_ID));
        when(guideRecipientResolver.findAssignedGuideAccountIdsForVehicle(VEHICLE_ID)).thenReturn(Set.of(GUIDE_ID));

        service.notifyAssignedDeviceOffline(device());

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(notificationService).createInApp(eq(NotificationType.TRACKER_ALERT), eq(NotificationPriority.HIGH),
                eq(NotificationCategory.SAFETY), eq("Thiết bị GPS học sinh mất kết nối"), body.capture(),
                eq(assignment.getId()), eq("DEVICE_OFFLINE"), any(), eq("tracking.device-offline"), any());
        assertThat(body.getValue()).contains("Trần Minh B", "5A1", "Cô Lê C", "0987654321");
    }

    private static GpsDevice device() {
        return GpsDevice.builder().id(DEVICE_ID).deviceCode("GPS-01").credentialRef("credential").build();
    }

    private static TrackerAssignment assignment(String type, UUID studentId, UUID vehicleId) {
        return TrackerAssignment.builder().id(UUID.randomUUID()).deviceId(DEVICE_ID).operationPlanId(PLAN_ID)
                .targetType(type).rosterStudentId(studentId).operationVehicleId(vehicleId).active(true).build();
    }
}
