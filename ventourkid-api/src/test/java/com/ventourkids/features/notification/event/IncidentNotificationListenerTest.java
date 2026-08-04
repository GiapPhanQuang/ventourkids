package com.ventourkids.features.notification.event;

import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentType;
import com.ventourkids.features.incident.event.IncidentCreatedEvent;
import com.ventourkids.features.incident.event.MissingStudentEscalatedEvent;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.notification.service.ParentNotificationRecipientResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IncidentNotificationListenerTest {

    private static final UUID INCIDENT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID TOUR_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID STUDENT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID PARENT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Mock
    private NotificationService notificationService;
    @Mock
    private ParentNotificationRecipientResolver recipientResolver;
    @Mock
    private NotificationRecipientResolver notificationRecipientResolver;
    @Mock
    private GuideNotificationRecipientResolver guideRecipientResolver;
    @Mock
    private IncidentReportRepository incidentReportRepository;

    @InjectMocks
    private IncidentNotificationListener listener;

    @Test
    void onIncidentCreated_notifiesParentsOfAffectedStudents() {
        when(recipientResolver.findParentAccountIdsForRosterStudents(TOUR_ID, List.of(STUDENT_ID)))
                .thenReturn(List.of(PARENT_ID));

        listener.onIncidentCreated(new IncidentCreatedEvent(
                INCIDENT_ID,
                TOUR_ID,
                TOUR_ID,
                IncidentType.MEDICAL,
                IncidentSeverity.HIGH,
                UUID.randomUUID(),
                "Hoc sinh bi nga",
                List.of(STUDENT_ID),
                Instant.now()));

        ArgumentCaptor<Set<UUID>> recipientsCaptor = ArgumentCaptor.forClass(Set.class);
        verify(notificationService).createInApp(
                eq(NotificationType.INCIDENT_ALERT),
                eq(NotificationPriority.HIGH),
                eq(NotificationCategory.SAFETY),
                eq("Cảnh báo: Sự cố y tế"),
                eq("Hoc sinh bi nga"),
                eq(INCIDENT_ID),
                eq("INCIDENT"),
                any(),
                eq("incident.created"),
                recipientsCaptor.capture());
        assertThat(recipientsCaptor.getValue()).containsExactly(PARENT_ID);
    }

    @Test
    void onIncidentCreated_skipsWhenNoAffectedStudents() {
        listener.onIncidentCreated(new IncidentCreatedEvent(
                INCIDENT_ID,
                TOUR_ID,
                TOUR_ID,
                IncidentType.MEDICAL,
                IncidentSeverity.HIGH,
                UUID.randomUUID(),
                "No students",
                List.of(),
                Instant.now()));

        verifyNoInteractions(notificationService);
    }

    @Test
    void onMissingStudentEscalated_notifiesLinkedParents() {
        IncidentReport report = new IncidentReport();
        report.setTourId(TOUR_ID);
        report.setTourInstanceId(TOUR_ID);
        when(incidentReportRepository.findById(INCIDENT_ID)).thenReturn(Optional.of(report));
        when(recipientResolver.findParentAccountIdsForRosterStudents(TOUR_ID, List.of(STUDENT_ID)))
                .thenReturn(List.of(PARENT_ID));
        when(notificationRecipientResolver.findActiveAccountIdsByRoleTypes(any())).thenReturn(Set.of());
        when(guideRecipientResolver.findAssignedGuideAccountIds(TOUR_ID)).thenReturn(Set.of());

        listener.onMissingStudentEscalated(new MissingStudentEscalatedEvent(
                INCIDENT_ID,
                TOUR_ID,
                STUDENT_ID,
                UUID.randomUUID(),
                null,
                null,
                "NONE",
                null,
                null,
                Instant.now()));

        verify(notificationService).createInApp(
                eq(NotificationType.MISSING_STUDENT),
                eq(NotificationPriority.CRITICAL),
                eq(NotificationCategory.SAFETY),
                eq("Cảnh báo mất liên lạc học sinh"),
                any(),
                eq(INCIDENT_ID),
                eq("INCIDENT"),
                any(),
                eq("incident.missing_student"),
                eq(Set.of(PARENT_ID)));
    }
}
