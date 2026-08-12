package com.ventourkids.features.facevector.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.facevector.dto.FaceEnrollmentReminderCandidate;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.repository.NotificationRepository;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.notification.service.ParentNotificationRecipientResolver;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FaceEnrollmentReminderServiceTest {

    private static final UUID PLAN_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID BOOKING_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID PACKAGE_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID LEAD_PROFILE = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
    private static final UUID SALE_ACCOUNT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID TEACHER_ACCOUNT = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID PARENT_ACCOUNT = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID STUDENT_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");

    @Mock
    private FaceEnrollmentStatusQuery faceEnrollmentStatusQuery;
    @Mock
    private NotificationService notificationService;
    @Mock
    private NotificationRecipientResolver recipientResolver;
    @Mock
    private ParentNotificationRecipientResolver parentRecipientResolver;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private TourPackageRepository tourPackageRepository;
    @Mock
    private EmailClient emailClient;

    private FaceEnrollmentReminderService service;

    @BeforeEach
    void setUp() {
        service = new FaceEnrollmentReminderService(
                faceEnrollmentStatusQuery,
                notificationService,
                recipientResolver,
                parentRecipientResolver,
                notificationRepository,
                bookingRepository,
                tourPackageRepository,
                emailClient,
                "7,3",
                true);
    }

    @Test
    void runReminders_sendsStaffAndParentNotifications() {
        LocalDate today = LocalDate.of(2026, 8, 1);
        LocalDate tourDate = today.plusDays(7);
        FaceEnrollmentReminderCandidate candidate = new FaceEnrollmentReminderCandidate(
                PLAN_ID, BOOKING_ID, LEAD_PROFILE, tourDate, 7, 4L);

        when(faceEnrollmentStatusQuery.findPlansDueForFaceReminder(eq(today), any()))
                .thenReturn(List.of(candidate));
        when(notificationRepository.existsBySourceEvent(any())).thenReturn(false);
        when(recipientResolver.findFaceEnrollmentReminderRecipients(BOOKING_ID, LEAD_PROFILE, PLAN_ID))
                .thenReturn(Set.of(SALE_ACCOUNT, TEACHER_ACCOUNT));
        when(recipientResolver.findActiveEmailsByAccountIds(Set.of(SALE_ACCOUNT, TEACHER_ACCOUNT)))
                .thenReturn(Set.of("sale@example.com", "teacher@example.com"));
        when(faceEnrollmentStatusQuery.listConsentedMissingRosterStudentIds(PLAN_ID))
                .thenReturn(List.of(STUDENT_ID));
        when(parentRecipientResolver.findParentAccountIdsForRosterStudents(eq(PLAN_ID), anyCollection()))
                .thenReturn(List.of(PARENT_ACCOUNT));
        when(recipientResolver.findActiveEmailsByAccountIds(Set.of(PARENT_ACCOUNT)))
                .thenReturn(Set.of("parent@example.com"));

        Booking booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setTourPackageId(PACKAGE_ID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        TourPackage tourPackage = new TourPackage();
        tourPackage.setName("Tour Đà Lạt");
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(tourPackage));

        int sent = service.runReminders(today);

        assertThat(sent).isEqualTo(1);
        verify(notificationService, times(2)).createInApp(
                eq(NotificationType.SYSTEM),
                eq(NotificationPriority.HIGH),
                eq(NotificationCategory.ACTIVITY),
                any(),
                any(),
                eq(PLAN_ID),
                eq("OPERATION_PLAN"),
                any(),
                any(),
                any());

        ArgumentCaptor<String> sourceCaptor = ArgumentCaptor.forClass(String.class);
        verify(notificationService, times(2)).createInApp(
                any(), any(), any(), any(), any(), any(), any(), any(), sourceCaptor.capture(), any());
        assertThat(sourceCaptor.getAllValues()).containsExactlyInAnyOrder(
                "face_enrollment.missing.d7:" + PLAN_ID,
                "face_enrollment.missing.parent.d7:" + PLAN_ID);

        verify(emailClient).sendFaceEnrollmentParentReminder(
                eq("parent@example.com"),
                eq("Tour Đà Lạt"),
                eq("08/08/2026"),
                eq(7));
    }

    @Test
    void runReminders_stillSucceedsWhenEmailFails() {
        LocalDate today = LocalDate.of(2026, 8, 1);
        FaceEnrollmentReminderCandidate candidate = new FaceEnrollmentReminderCandidate(
                PLAN_ID, BOOKING_ID, LEAD_PROFILE, today.plusDays(7), 7, 1L);

        when(faceEnrollmentStatusQuery.findPlansDueForFaceReminder(eq(today), any()))
                .thenReturn(List.of(candidate));
        when(notificationRepository.existsBySourceEvent(any())).thenReturn(false);
        when(recipientResolver.findFaceEnrollmentReminderRecipients(BOOKING_ID, LEAD_PROFILE, PLAN_ID))
                .thenReturn(Set.of(SALE_ACCOUNT));
        when(recipientResolver.findActiveEmailsByAccountIds(Set.of(SALE_ACCOUNT)))
                .thenReturn(Set.of("sale@example.com"));
        when(faceEnrollmentStatusQuery.listConsentedMissingRosterStudentIds(PLAN_ID))
                .thenReturn(List.of());
        when(parentRecipientResolver.findParentAccountIdsForRosterStudents(eq(PLAN_ID), anyCollection()))
                .thenReturn(List.of());
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());
        doThrow(new RuntimeException("SMTP down")).when(emailClient)
                .sendFaceEnrollmentReminder(any(), any(), any(), anyInt(), anyLong());

        int sent = service.runReminders(today);

        assertThat(sent).isEqualTo(1);
        verify(notificationService).createInApp(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void runReminders_skipsWhenAlreadySent() {
        LocalDate today = LocalDate.of(2026, 8, 1);
        FaceEnrollmentReminderCandidate candidate = new FaceEnrollmentReminderCandidate(
                PLAN_ID, BOOKING_ID, LEAD_PROFILE, today.plusDays(3), 3, 2L);

        when(faceEnrollmentStatusQuery.findPlansDueForFaceReminder(eq(today), any()))
                .thenReturn(List.of(candidate));
        when(notificationRepository.existsBySourceEvent(any())).thenReturn(true);

        int sent = service.runReminders(today);

        assertThat(sent).isZero();
        verifyNoInteractions(notificationService);
        verifyNoInteractions(emailClient);
        verify(recipientResolver, never()).findFaceEnrollmentReminderRecipients(any(), any(), any());
    }

    @Test
    void runReminders_skipsWhenNoCandidates() {
        LocalDate today = LocalDate.of(2026, 8, 1);
        when(faceEnrollmentStatusQuery.findPlansDueForFaceReminder(eq(today), any()))
                .thenReturn(List.of());

        int sent = service.runReminders(today);

        assertThat(sent).isZero();
        verifyNoInteractions(notificationService);
        verifyNoInteractions(notificationRepository);
        verifyNoInteractions(emailClient);
    }

    @Test
    void runReminders_sendsParentsEvenWithoutStaffRecipients() {
        LocalDate today = LocalDate.of(2026, 8, 1);
        FaceEnrollmentReminderCandidate candidate = new FaceEnrollmentReminderCandidate(
                PLAN_ID, BOOKING_ID, null, today.plusDays(7), 7, 1L);

        when(faceEnrollmentStatusQuery.findPlansDueForFaceReminder(eq(today), any()))
                .thenReturn(List.of(candidate));
        when(notificationRepository.existsBySourceEvent(any())).thenReturn(false);
        when(recipientResolver.findFaceEnrollmentReminderRecipients(BOOKING_ID, null, PLAN_ID))
                .thenReturn(Set.of());
        when(faceEnrollmentStatusQuery.listConsentedMissingRosterStudentIds(PLAN_ID))
                .thenReturn(List.of(STUDENT_ID));
        when(parentRecipientResolver.findParentAccountIdsForRosterStudents(eq(PLAN_ID), anyCollection()))
                .thenReturn(List.of(PARENT_ACCOUNT));
        when(recipientResolver.findActiveEmailsByAccountIds(Set.of(PARENT_ACCOUNT)))
                .thenReturn(Set.of("parent@example.com"));
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());

        int sent = service.runReminders(today);

        assertThat(sent).isEqualTo(1);
        verify(notificationService).createInApp(
                any(), any(), any(),
                eq("Còn 7 ngày: hoàn tất khuôn mặt cho con"),
                any(), eq(PLAN_ID), any(), any(),
                eq("face_enrollment.missing.parent.d7:" + PLAN_ID),
                eq(Set.of(PARENT_ACCOUNT)));
        verify(emailClient).sendFaceEnrollmentParentReminder(
                eq("parent@example.com"), any(), any(), eq(7));
    }

    @Test
    void sourceEvent_formatsStableKey() {
        assertThat(FaceEnrollmentReminderService.staffSourceEvent(7, PLAN_ID))
                .isEqualTo("face_enrollment.missing.d7:" + PLAN_ID);
        assertThat(FaceEnrollmentReminderService.parentSourceEvent(7, PLAN_ID))
                .isEqualTo("face_enrollment.missing.parent.d7:" + PLAN_ID);
    }
}
