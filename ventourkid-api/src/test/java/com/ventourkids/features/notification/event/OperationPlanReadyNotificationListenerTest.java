package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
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
class OperationPlanReadyNotificationListenerTest {

    private static final UUID PLAN_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID BOOKING_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID PACKAGE_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID GUIDE_ACCOUNT = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    @Mock
    private NotificationService notificationService;
    @Mock
    private GuideNotificationRecipientResolver guideRecipientResolver;
    @Mock
    private OperationPlanRepository operationPlanRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private TourPackageRepository tourPackageRepository;

    @InjectMocks
    private OperationPlanReadyNotificationListener listener;

    @Test
    void onReady_skipsWhenNoGuidesAssigned() {
        when(guideRecipientResolver.findAssignedGuideAccountIds(PLAN_ID)).thenReturn(Set.of());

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
}
