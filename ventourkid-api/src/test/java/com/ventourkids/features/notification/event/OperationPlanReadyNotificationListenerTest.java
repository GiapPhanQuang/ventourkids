package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.LifecycleEmailDispatcher;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.notification.service.ParentNotificationRecipientResolver;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.event.OperationPlanEvents;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OperationPlanReadyNotificationListenerTest {

    private static final UUID PLAN_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID BOOKING_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID PACKAGE_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID GUIDE_ACCOUNT = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
    private static final UUID PARENT_ACCOUNT = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");

    @Mock
    private NotificationService notificationService;
    @Mock
    private GuideNotificationRecipientResolver guideRecipientResolver;
    @Mock
    private com.ventourkids.features.notification.service.GuideTourAssignmentNotifier guideTourAssignmentNotifier;
    @Mock
    private NotificationRecipientResolver recipientResolver;
    @Mock
    private ParentNotificationRecipientResolver parentRecipientResolver;
    @Mock
    private LifecycleEmailDispatcher lifecycleEmailDispatcher;
    @Mock
    private OperationPlanRepository operationPlanRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private TourPackageRepository tourPackageRepository;

    @InjectMocks
    private OperationPlanReadyNotificationListener listener;

    @Test
    void onReady_skipsGuideInAppWhenNoGuidesAssigned_butStillLoadsPlanForStakeholderMail() {
        when(guideRecipientResolver.findAssignedGuideAccountIds(PLAN_ID)).thenReturn(Set.of());
        OperationPlan plan = new OperationPlan();
        plan.setId(PLAN_ID);
        plan.setBookingId(BOOKING_ID);
        when(operationPlanRepository.findById(PLAN_ID)).thenReturn(Optional.of(plan));
        when(recipientResolver.findBookingStakeholderAccountIds(BOOKING_ID, true, true))
                .thenReturn(Set.of());
        when(parentRecipientResolver.findParentAccountIdsForTour(PLAN_ID)).thenReturn(List.of());

        listener.onOperationPlanReady(new OperationPlanEvents.Ready(PLAN_ID, UUID.randomUUID(), Instant.now()));

        verifyNoInteractions(notificationService);
    }

    @Test
    void onReady_notifiesAssignedGuides() {
        when(guideRecipientResolver.findAssignedGuideAccountIds(PLAN_ID)).thenReturn(Set.of(GUIDE_ACCOUNT));

        OperationPlan plan = new OperationPlan();
        plan.setId(PLAN_ID);
        plan.setBookingId(BOOKING_ID);
        plan.setPlannedDate(LocalDate.of(2026, 8, 15));
        when(operationPlanRepository.findById(PLAN_ID)).thenReturn(Optional.of(plan));

        Booking booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setTourPackageId(PACKAGE_ID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        TourPackage tourPackage = new TourPackage();
        tourPackage.setId(PACKAGE_ID);
        tourPackage.setName("Tour Da Lat");
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(tourPackage));

        when(recipientResolver.findBookingStakeholderAccountIds(BOOKING_ID, true, true))
                .thenReturn(Set.of());
        when(parentRecipientResolver.findParentAccountIdsForTour(PLAN_ID)).thenReturn(List.of());

        listener.onOperationPlanReady(new OperationPlanEvents.Ready(PLAN_ID, UUID.randomUUID(), Instant.now()));

        ArgumentCaptor<Set<UUID>> recipientsCaptor = ArgumentCaptor.forClass(Set.class);
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(notificationService).createInApp(
                eq(NotificationType.TOUR_READY),
                eq(NotificationPriority.HIGH),
                eq(NotificationCategory.ACTIVITY),
                eq("Tour bạn phụ trách đã sẵn sàng"),
                bodyCaptor.capture(),
                eq(PLAN_ID),
                eq("OPERATION_PLAN"),
                any(),
                eq("operation_plan.ready"),
                recipientsCaptor.capture());

        assertThat(recipientsCaptor.getValue()).containsExactly(GUIDE_ACCOUNT);
        assertThat(bodyCaptor.getValue()).contains("Tour Da Lat");
        assertThat(bodyCaptor.getValue()).contains("15/08/2026");
    }

    @Test
    void onStarted_sendsParentToDashboardAndGuideToItinerary() {
        when(parentRecipientResolver.findParentAccountIdsForTour(PLAN_ID))
                .thenReturn(List.of(PARENT_ACCOUNT));
        when(guideRecipientResolver.findAssignedGuideAccountIds(PLAN_ID))
                .thenReturn(Set.of(GUIDE_ACCOUNT));
        when(recipientResolver.findBookingStakeholderAccountIds(BOOKING_ID, true, true))
                .thenReturn(Set.of());

        OperationPlan plan = new OperationPlan();
        plan.setId(PLAN_ID);
        plan.setBookingId(BOOKING_ID);
        plan.setPlannedDate(LocalDate.of(2026, 8, 16));
        when(operationPlanRepository.findById(PLAN_ID)).thenReturn(Optional.of(plan));

        Booking booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setTourPackageId(PACKAGE_ID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        TourPackage tourPackage = new TourPackage();
        tourPackage.setId(PACKAGE_ID);
        tourPackage.setName("Tour Da Lat");
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(tourPackage));

        listener.onOperationPlanStarted(new OperationPlanEvents.Started(PLAN_ID, UUID.randomUUID(), Instant.now()));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Set<UUID>> recipientsCaptor = ArgumentCaptor.forClass(Set.class);
        verify(notificationService, times(2)).createInApp(
                eq(NotificationType.TOUR_STATUS_UPDATE),
                eq(NotificationPriority.HIGH),
                eq(NotificationCategory.ACTIVITY),
                eq("Tour đã bắt đầu"),
                any(),
                eq(PLAN_ID),
                eq("OPERATION_PLAN"),
                payloadCaptor.capture(),
                eq("operation_plan.started"),
                recipientsCaptor.capture());

        List<Map<String, Object>> payloads = payloadCaptor.getAllValues();
        List<Set<UUID>> recipientBatches = recipientsCaptor.getAllValues();
        Map<UUID, String> pathByRecipient = new java.util.HashMap<>();
        for (int i = 0; i < payloads.size(); i++) {
            String mobilePath = String.valueOf(payloads.get(i).get("mobileActionPath"));
            for (UUID accountId : recipientBatches.get(i)) {
                pathByRecipient.put(accountId, mobilePath);
            }
        }
        assertThat(pathByRecipient.get(GUIDE_ACCOUNT)).isEqualTo("/guide/itinerary?tourId=" + PLAN_ID);
        assertThat(pathByRecipient.get(PARENT_ACCOUNT)).isEqualTo("/parent/dashboard?tourId=" + PLAN_ID);
    }
}
