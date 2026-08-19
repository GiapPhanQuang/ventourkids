package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.event.BookingStatusChangedEvent;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.booking.service.BookingTransitionEvent;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingNotificationListenerTest {

    private static final UUID BOOKING_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID SCHOOL_ACCOUNT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SALES_A = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID SALES_B = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Mock
    private NotificationService notificationService;
    @Mock
    private NotificationRecipientResolver recipientResolver;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private ContractRepository contractRepository;
    @Mock
    private TourPackageRepository tourPackageRepository;
    @Mock
    private OperationPlanRepository operationPlanRepository;

    @InjectMocks
    private BookingNotificationListener listener;

    @Test
    void schoolSubmit_notifiesAllSalesNotSchool() {
        Booking booking = unclaimedPending();
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(recipientResolver.findActiveAccountIdsByRoleTypes(Set.of("SALES_STAFF")))
                .thenReturn(Set.of(SALES_A, SALES_B, SCHOOL_ACCOUNT));

        listener.onBookingStatusChanged(new BookingStatusChangedEvent(
                BOOKING_ID, BookingStatus.DRAFT, BookingStatus.PENDING,
                BookingTransitionEvent.SUBMIT, SCHOOL_ACCOUNT, Instant.now()));

        ArgumentCaptor<Set<UUID>> recipients = ArgumentCaptor.forClass(Set.class);
        ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
        verify(notificationService).createInApp(
                eq(NotificationType.BOOKING_UPDATE),
                eq(NotificationPriority.HIGH),
                eq(NotificationCategory.ACTIVITY),
                eq("Yêu cầu booking mới cần nhận"),
                any(),
                eq(BOOKING_ID),
                eq("BOOKING"),
                payload.capture(),
                eq("booking.submitted_unclaimed"),
                recipients.capture());
        assertThat(recipients.getValue()).containsExactlyInAnyOrder(SALES_A, SALES_B);
        assertThat(payload.getValue().get("actionPath")).isEqualTo("/sales/bookings");
        verify(recipientResolver, never()).findBookingStakeholderAccountIds(any(), eq(true), eq(true));
    }

    @Test
    void salesClaim_notifiesSchoolOnly() {
        Booking booking = unclaimedPending();
        booking.setSalesStaffProfileId(UUID.randomUUID());
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(recipientResolver.findBookingStakeholderAccountIds(BOOKING_ID, true, false))
                .thenReturn(Set.of(SCHOOL_ACCOUNT, SALES_A));

        listener.onBookingStatusChanged(new BookingStatusChangedEvent(
                BOOKING_ID, BookingStatus.PENDING, BookingStatus.IN_CONSULTATION,
                BookingTransitionEvent.CLAIM, SALES_A, Instant.now()));

        ArgumentCaptor<Set<UUID>> recipients = ArgumentCaptor.forClass(Set.class);
        ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
        verify(notificationService).createInApp(
                eq(NotificationType.BOOKING_UPDATE),
                eq(NotificationPriority.NORMAL),
                eq(NotificationCategory.ACTIVITY),
                eq("Booking đã được tiếp nhận"),
                any(),
                eq(BOOKING_ID),
                eq("BOOKING"),
                payload.capture(),
                eq("booking.claimed_by_sales"),
                recipients.capture());
        assertThat(recipients.getValue()).containsExactly(SCHOOL_ACCOUNT);
        assertThat(payload.getValue().get("actionPath")).isEqualTo("/school-rep/bookings/" + BOOKING_ID);
        verify(recipientResolver).findBookingStakeholderAccountIds(BOOKING_ID, false, true);
    }

    @Test
    void managerAssign_notifiesSchoolAndAssignedSales() {
        UUID manager = UUID.fromString("44444444-4444-4444-4444-444444444444");
        Booking booking = unclaimedPending();
        booking.setSalesStaffProfileId(UUID.randomUUID());
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(recipientResolver.findBookingStakeholderAccountIds(BOOKING_ID, true, false))
                .thenReturn(Set.of(SCHOOL_ACCOUNT));
        when(recipientResolver.findBookingStakeholderAccountIds(BOOKING_ID, false, true))
                .thenReturn(Set.of(SALES_A));

        listener.onBookingStatusChanged(new BookingStatusChangedEvent(
                BOOKING_ID, BookingStatus.PENDING, BookingStatus.IN_CONSULTATION,
                BookingTransitionEvent.CLAIM, manager, Instant.now()));

        ArgumentCaptor<String> titles = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Set<UUID>> recipients = ArgumentCaptor.forClass(Set.class);
        verify(notificationService, org.mockito.Mockito.times(2)).createInApp(
                eq(NotificationType.BOOKING_UPDATE),
                any(),
                eq(NotificationCategory.ACTIVITY),
                titles.capture(),
                any(),
                eq(BOOKING_ID),
                eq("BOOKING"),
                any(),
                any(),
                recipients.capture());
        assertThat(titles.getAllValues()).containsExactly(
                "Booking đã được tiếp nhận",
                "Bạn được giao phụ trách booking");
        assertThat(recipients.getAllValues().get(0)).containsExactly(SCHOOL_ACCOUNT);
        assertThat(recipients.getAllValues().get(1)).containsExactly(SALES_A);
    }

    private static Booking unclaimedPending() {
        Booking booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setStatus(BookingStatus.PENDING);
        booking.setSalesStaffProfileId(null);
        return booking;
    }
}
