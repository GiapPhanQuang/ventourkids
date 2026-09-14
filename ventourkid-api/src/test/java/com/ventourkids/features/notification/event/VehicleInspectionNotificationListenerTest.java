package com.ventourkids.features.notification.event;

import com.ventourkids.features.attendance.event.VehicleInspectionFailedEvent;
import com.ventourkids.features.attendance.event.VehicleReplacedAfterInspectionFailEvent;
import com.ventourkids.features.attendance.repository.VehicleInspectionJdbcRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.LifecycleEmailDispatcher;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VehicleInspectionNotificationListenerTest {

    @Mock
    private NotificationService notificationService;
    @Mock
    private NotificationRecipientResolver recipientResolver;
    @Mock
    private LifecycleEmailDispatcher lifecycleEmailDispatcher;
    @Mock
    private VehicleInspectionJdbcRepository inspectionRepo;

    private VehicleInspectionNotificationListener listener;

    @BeforeEach
    void setUp() {
        listener = new VehicleInspectionNotificationListener(
                notificationService, recipientResolver, lifecycleEmailDispatcher, inspectionRepo);
    }

    @Test
    void onFail_notifiesLeadOperatorOnly_notSchool() {
        UUID planId = UUID.randomUUID();
        UUID leadProfile = UUID.randomUUID();
        UUID leadAccount = UUID.randomUUID();
        when(inspectionRepo.findLeadOperatorStaffProfileId(planId)).thenReturn(leadProfile);
        when(recipientResolver.findAccountIdsByProfileIds(List.of(leadProfile)))
                .thenReturn(Set.of(leadAccount));
        when(inspectionRepo.findTourLabel(planId)).thenReturn("Tour A");
        when(inspectionRepo.findSchoolName(planId)).thenReturn("School A");

        VehicleInspectionFailedEvent event = new VehicleInspectionFailedEvent(
                planId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Camera hong",
                Map.of("camera", false),
                List.of("camera"),
                "51B-1",
                "Driver",
                1);

        listener.onVehicleInspectionFailed(event);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<UUID>> recipients = ArgumentCaptor.forClass(Set.class);
        verify(notificationService, times(1)).createInApp(
                eq(NotificationType.VEHICLE_INSPECTION_FAILED),
                eq(NotificationPriority.HIGH),
                eq(NotificationCategory.SAFETY),
                any(),
                any(),
                eq(planId),
                eq("OPERATION_PLAN"),
                any(),
                any(),
                recipients.capture());
        assertThat(recipients.getValue()).containsExactly(leadAccount);
        verify(recipientResolver, never()).findSchoolRepresentativeAccountIds(any(), any());
        verify(recipientResolver, never()).findActiveAccountIdsByRoleTypes(any());
        verify(lifecycleEmailDispatcher, times(1)).send(any(), any(), any(), any(), any());
    }

    @Test
    void onFail_fallsBackToOpsStaffAndTourManagersWhenLeadMissing() {
        UUID planId = UUID.randomUUID();
        UUID ops = UUID.randomUUID();
        when(inspectionRepo.findLeadOperatorStaffProfileId(planId)).thenReturn(null);
        when(recipientResolver.findActiveAccountIdsByRoleTypes(
                List.of("TOUR_OPERATOR_STAFF", "TOUR_MANAGER")))
                .thenReturn(Set.of(ops));
        when(inspectionRepo.findTourLabel(planId)).thenReturn("Tour A");
        when(inspectionRepo.findSchoolName(planId)).thenReturn("School A");

        listener.onVehicleInspectionFailed(new VehicleInspectionFailedEvent(
                planId, UUID.randomUUID(), null, UUID.randomUUID(), "reason",
                Map.of(), List.of("seatBelts"), null, null, 0));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<UUID>> recipients = ArgumentCaptor.forClass(Set.class);
        verify(notificationService).createInApp(
                eq(NotificationType.VEHICLE_INSPECTION_FAILED),
                any(),
                any(),
                any(),
                any(),
                eq(planId),
                any(),
                any(),
                any(),
                recipients.capture());
        assertThat(recipients.getValue()).containsExactly(ops);
    }

    @Test
    void onReplace_notifiesSchoolAndVehicleTeachers_withVehicleInfo() {
        UUID planId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        UUID school = UUID.randomUUID();
        UUID teacher = UUID.randomUUID();
        when(inspectionRepo.findTourLabel(planId)).thenReturn("Tour A");
        when(inspectionRepo.findSchoolName(planId)).thenReturn("School A");
        when(inspectionRepo.findBookingId(planId)).thenReturn(UUID.randomUUID());
        when(recipientResolver.findSchoolRepresentativeAccountIds(eq(planId), isNull()))
                .thenReturn(Set.of(school));
        when(recipientResolver.findVehicleTeacherAccountIds(planId, vehicleId))
                .thenReturn(Set.of(teacher));

        listener.onVehicleReplaced(new VehicleReplacedAfterInspectionFailEvent(
                planId,
                vehicleId,
                UUID.randomUUID(),
                "51B-OLD",
                "Old Driver",
                "0900000000",
                "51B-NEW",
                "New Driver",
                "0911111111"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<UUID>> recipients = ArgumentCaptor.forClass(Set.class);
        ArgumentCaptor<String> bodies = ArgumentCaptor.forClass(String.class);
        verify(notificationService, times(2)).createInApp(
                eq(NotificationType.VEHICLE_REPLACED_AFTER_INSPECTION),
                eq(NotificationPriority.HIGH),
                eq(NotificationCategory.SAFETY),
                any(),
                bodies.capture(),
                eq(planId),
                eq("OPERATION_PLAN"),
                any(),
                any(),
                recipients.capture());
        assertThat(recipients.getAllValues()).containsExactlyInAnyOrder(
                Set.of(school), Set.of(teacher));
        assertThat(bodies.getAllValues())
                .allMatch(body -> body.contains("51B-NEW") || body.contains("51B-OLD"));
        verify(lifecycleEmailDispatcher, times(2)).send(any(), any(), any(), any(), any());
    }
}
