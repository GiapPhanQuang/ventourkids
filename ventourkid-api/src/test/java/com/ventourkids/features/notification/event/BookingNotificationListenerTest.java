package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingTransferHistory;
import com.ventourkids.features.booking.event.BookingStatusChangedEvent;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.booking.service.BookingAssignedEvent;
import com.ventourkids.features.booking.service.BookingTransitionEvent;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.SalesStaffProfile;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.SalesStaffProfileRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.LifecycleEmailDispatcher;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.notification.service.ParentNotificationRecipientResolver;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingNotificationListenerTest {

    private static final UUID BOOKING_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID SCHOOL_ACCOUNT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SCHOOL_REP_PROFILE = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID SALES_A = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID SALES_B = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Mock
    private NotificationService notificationService;
    @Mock
    private NotificationRecipientResolver recipientResolver;
    @Mock
    private GuideNotificationRecipientResolver guideRecipientResolver;
    @Mock
    private ParentNotificationRecipientResolver parentRecipientResolver;
    @Mock
    private LifecycleEmailDispatcher lifecycleEmailDispatcher;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private ContractRepository contractRepository;
    @Mock
    private TourPackageRepository tourPackageRepository;
    @Mock
    private OperationPlanRepository operationPlanRepository;
    @Mock
    private SalesStaffProfileRepository salesStaffProfileRepository;
    @Mock
    private SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private EmailClient emailClient;

    @InjectMocks
    private BookingNotificationListener listener;

    /**
     * ADR-ALT-ASSIGN: Khi Trường submit booking ONLINE (DRAFT→PENDING, salesStaffProfileId=null),
     * BookingNotificationListener bỏ qua việc gửi notification "hàng đợi" (booking.submitted_unclaimed).
     * Thay vào đó, BookingAssignmentService sẽ auto-assign ngay lập tức và bắn BookingAssignedEvent
     * để gửi notification cho Sale được gán và Trường.
     */
    @Test
    void schoolSubmit_online_skipsUnclaimedQueueNotification_becauseAutoAssignHandlesIt() {
        Booking booking = unclaimedPending();
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        listener.onBookingStatusChanged(new BookingStatusChangedEvent(
                BOOKING_ID, BookingStatus.DRAFT, BookingStatus.PENDING,
                BookingTransitionEvent.SUBMIT, SCHOOL_ACCOUNT, Instant.now()));

        verify(notificationService, never()).createInApp(any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any());
    }

    @Test
    void autoAssignClaim_skipsDuplicateClaimNotifications() {
        Booking booking = unclaimedPending();
        booking.setSalesStaffProfileId(UUID.randomUUID());
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        listener.onBookingStatusChanged(new BookingStatusChangedEvent(
                BOOKING_ID, BookingStatus.PENDING, BookingStatus.IN_CONSULTATION,
                BookingTransitionEvent.CLAIM, SALES_A, Instant.now(), "AUTO_ASSIGN"));

        verify(notificationService, never()).createInApp(any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any());
    }

    @Test
    void firstAssign_notifiesSchoolAsAssignedNotChanged() {
        UUID salesProfileId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        Booking booking = unclaimedPending();
        booking.setSalesStaffProfileId(salesProfileId);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(salesStaffProfileRepository.findById(salesProfileId))
                .thenReturn(Optional.of(salesProfile(
                        salesProfileId, SALES_A, "Nguyễn Văn A", "sale.a@example.com", "0901111111")));
        when(recipientResolver.findBookingStakeholderAccountIds(BOOKING_ID, true, false))
                .thenReturn(Set.of(SCHOOL_ACCOUNT));
        Account school = schoolAccount(SCHOOL_ACCOUNT, "school@example.com");
        when(accountRepository.findAllById(Set.of(SCHOOL_ACCOUNT))).thenReturn(List.of(school));
        when(schoolRepresentativeProfileRepository.findById(SCHOOL_REP_PROFILE))
                .thenReturn(Optional.of(schoolRep()));

        listener.onBookingAssigned(new BookingAssignedEvent(
                BOOKING_ID, null, salesProfileId,
                BookingTransferHistory.AssignmentType.AUTO_ASSIGN, null));

        ArgumentCaptor<String> titles = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> bodies = ArgumentCaptor.forClass(String.class);
        verify(notificationService, org.mockito.Mockito.atLeastOnce()).createInApp(
                eq(NotificationType.BOOKING_UPDATE),
                any(),
                eq(NotificationCategory.ACTIVITY),
                titles.capture(),
                bodies.capture(),
                eq(BOOKING_ID),
                eq("BOOKING"),
                any(),
                any(),
                any());
        assertThat(titles.getAllValues()).contains("Đã phân công nhân viên tư vấn");
        assertThat(titles.getAllValues()).doesNotContain("Nhân viên tư vấn của bạn đã thay đổi");
        assertThat(bodies.getAllValues()).anyMatch(body -> body.contains("đã được phân công cho Nguyễn Văn A"));
        verify(emailClient).sendBookingAssignedToSalesNotice(
                eq("sale.a@example.com"),
                any(),
                eq("01/09/2026"),
                any(),
                eq("THPT ABC"),
                eq("12 Nguyễn Huệ"),
                eq("0281111222"),
                eq("school.org@example.com"),
                eq("Cô Lan"),
                eq("0902222333"),
                eq("lan@school.vn"));
        verify(emailClient).sendBookingSalesChangedSchoolNotice(
                eq("school@example.com"),
                any(),
                eq("01/09/2026"),
                eq(true),
                eq("Nguyễn Văn A"),
                eq("0901111111"),
                eq("sale.a@example.com"));
    }

    @Test
    void laterAssign_notifiesSchoolThatSalesChanged() {
        UUID oldSales = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        UUID newSales = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
        Booking booking = unclaimedPending();
        booking.setSalesStaffProfileId(newSales);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(salesStaffProfileRepository.findById(oldSales))
                .thenReturn(Optional.of(salesProfile(oldSales, SALES_A, "Sale A", "sale.a@example.com", "0901111111")));
        when(salesStaffProfileRepository.findById(newSales))
                .thenReturn(Optional.of(salesProfile(newSales, SALES_B, "Sale B", "sale.b@example.com", "0909999888")));
        when(recipientResolver.findBookingStakeholderAccountIds(BOOKING_ID, true, false))
                .thenReturn(Set.of(SCHOOL_ACCOUNT));
        Account school = schoolAccount(SCHOOL_ACCOUNT, "school@example.com");
        when(accountRepository.findAllById(Set.of(SCHOOL_ACCOUNT))).thenReturn(List.of(school));
        when(schoolRepresentativeProfileRepository.findById(SCHOOL_REP_PROFILE))
                .thenReturn(Optional.of(schoolRep()));

        listener.onBookingAssigned(new BookingAssignedEvent(
                BOOKING_ID, oldSales, newSales,
                BookingTransferHistory.AssignmentType.MANAGER_REASSIGN, SCHOOL_ACCOUNT));

        ArgumentCaptor<String> titles = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> bodies = ArgumentCaptor.forClass(String.class);
        verify(notificationService, org.mockito.Mockito.atLeastOnce()).createInApp(
                eq(NotificationType.BOOKING_UPDATE),
                any(),
                eq(NotificationCategory.ACTIVITY),
                titles.capture(),
                bodies.capture(),
                eq(BOOKING_ID),
                eq("BOOKING"),
                any(),
                any(),
                any());
        assertThat(titles.getAllValues()).contains("Nhân viên tư vấn của bạn đã thay đổi");
        assertThat(bodies.getAllValues()).anyMatch(body -> body.contains("hiện do Sale B phụ trách"));
        verify(emailClient).sendBookingAssignedToSalesNotice(
                eq("sale.b@example.com"),
                any(),
                eq("01/09/2026"),
                any(),
                eq("THPT ABC"),
                eq("12 Nguyễn Huệ"),
                eq("0281111222"),
                eq("school.org@example.com"),
                eq("Cô Lan"),
                eq("0902222333"),
                eq("lan@school.vn"));
        verify(emailClient).sendBookingSalesChangedSchoolNotice(
                eq("school@example.com"),
                any(),
                eq("01/09/2026"),
                eq(false),
                eq("Sale B"),
                eq("0909999888"),
                eq("sale.b@example.com"));
    }

    private static SalesStaffProfile salesProfile(
            UUID profileId, UUID accountId, String fullName, String email, String phone) {
        Account account = new Account();
        account.setId(accountId);
        account.setFullName(fullName);
        account.setEmail(email);
        account.setPhoneNumber(phone);
        SalesStaffProfile profile = new SalesStaffProfile();
        profile.setId(profileId);
        profile.setAccount(account);
        return profile;
    }

    private static Account schoolAccount(UUID accountId, String email) {
        Account account = new Account();
        account.setId(accountId);
        account.setEmail(email);
        account.setFullName("School Rep");
        return account;
    }

    private static SchoolRepresentativeProfile schoolRep() {
        School school = new School();
        school.setId(UUID.randomUUID());
        school.setName("THPT ABC");
        school.setAddressLine("12 Nguyễn Huệ");
        school.setPhone("0281111222");
        school.setEmail("school.org@example.com");

        SchoolRepresentativeProfile rep = new SchoolRepresentativeProfile();
        rep.setId(SCHOOL_REP_PROFILE);
        rep.setSchool(school);
        rep.setFullName("Cô Lan");
        rep.setContactPhone("0902222333");
        rep.setContactEmail("lan@school.vn");
        return rep;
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
        booking.setSchoolRepresentativeProfileId(SCHOOL_REP_PROFILE);
        booking.setDesiredTourDate(LocalDate.of(2026, 9, 1));
        return booking;
    }

    @Test
    void proposalRejected_emailsSalesOnly_notSchool() {
        Booking booking = unclaimedPending();
        booking.setSalesStaffProfileId(UUID.randomUUID());
        booking.setStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(recipientResolver.findBookingStakeholderAccountIds(BOOKING_ID, true, true))
                .thenReturn(Set.of(SCHOOL_ACCOUNT, SALES_A));
        when(recipientResolver.findBookingStakeholderAccountIds(BOOKING_ID, false, true))
                .thenReturn(Set.of(SALES_A));

        listener.onBookingStatusChanged(new BookingStatusChangedEvent(
                BOOKING_ID, BookingStatus.PROPOSAL_SENT, BookingStatus.IN_CONSULTATION,
                BookingTransitionEvent.PROPOSAL_REJECTED, SCHOOL_ACCOUNT, Instant.now(), "Giá cao"));

        verify(lifecycleEmailDispatcher).send(
                eq(Set.of(SALES_A)),
                eq(SCHOOL_ACCOUNT),
                eq("Trường đã từ chối đề xuất – VentourKids"),
                eq("Trường đã từ chối đề xuất"),
                org.mockito.ArgumentMatchers.contains("Giá cao"));
        verify(lifecycleEmailDispatcher, never()).send(
                eq(Set.of(SCHOOL_ACCOUNT)),
                any(),
                any(),
                any(),
                any());
    }

    @Test
    void tourConfirmed_emailsOperators() {
        Booking booking = unclaimedPending();
        booking.setSalesStaffProfileId(UUID.randomUUID());
        booking.setStatus(BookingStatus.CONFIRMED);
        UUID ops = UUID.fromString("77777777-7777-7777-7777-777777777777");
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(recipientResolver.findBookingStakeholderAccountIds(BOOKING_ID, true, true))
                .thenReturn(Set.of(SCHOOL_ACCOUNT, SALES_A));
        when(recipientResolver.findActiveAccountIdsByRoleTypes(Set.of("TOUR_OPERATOR_STAFF", "TOUR_MANAGER")))
                .thenReturn(Set.of(ops));
        when(operationPlanRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.empty());

        listener.onBookingStatusChanged(new BookingStatusChangedEvent(
                BOOKING_ID, BookingStatus.ACCEPTED, BookingStatus.CONFIRMED,
                BookingTransitionEvent.TOUR_CONFIRMED, SALES_A, Instant.now()));

        verify(lifecycleEmailDispatcher).send(
                eq(Set.of(SCHOOL_ACCOUNT, SALES_A)),
                eq(SALES_A),
                eq("Chuyến tham quan đã được xác nhận – VentourKids"),
                eq("Chuyến tham quan đã được xác nhận"),
                any());
        verify(lifecycleEmailDispatcher).send(
                eq(Set.of(ops)),
                eq(null),
                eq("Chuyến mới cần lập kế hoạch vận hành – VentourKids"),
                eq("Chuyến mới cần lập kế hoạch vận hành"),
                any());
    }
}
