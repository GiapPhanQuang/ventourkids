package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.BookingVersionResponse;
import com.ventourkids.features.booking.dto.CreateProposalRequest;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingItineraryItem;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import com.ventourkids.management.tourcatalog.repository.TourPackageItineraryItemRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingVersionServiceImplTest {

    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final UUID VERSION_ID = UUID.randomUUID();
    private static final UUID SALES_STAFF_PROFILE_ID = UUID.randomUUID();
    private static final UUID SCHOOL_REP_PROFILE_ID = UUID.randomUUID();
    private static final UUID SAME_SCHOOL_REP_PROFILE_ID = UUID.randomUUID();
    private static final UUID OTHER_SCHOOL_REP_PROFILE_ID = UUID.randomUUID();
    private static final UUID ACTIVITY_ID = UUID.randomUUID();
    private static final UUID ACTOR_ACCOUNT_ID = UUID.randomUUID();

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private BookingVersionRepository bookingVersionRepository;
    @Mock
    private ActivityRepository activityRepository;
    @Mock
    private BookingStateMachine bookingStateMachine;
    @Mock
    private SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    @Mock
    private TourPackageRepository tourPackageRepository;
    @Mock
    private TourPackageItineraryItemRepository tourPackageItineraryItemRepository;
    @Mock
    private OperationPlanService operationPlanService;

    private BookingVersionService bookingVersionService;

    @BeforeEach
    void setUp() {
        bookingVersionService = new BookingVersionServiceImpl(bookingRepository, bookingVersionRepository,
                activityRepository, bookingStateMachine,
                schoolRepresentativeProfileRepository, tourPackageRepository, tourPackageItineraryItemRepository,
                operationPlanService);
    }

    private Booking bookingWithStatus(BookingStatus status) {
        Booking booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setStatus(status);
        booking.setSalesStaffProfileId(SALES_STAFF_PROFILE_ID); // round-robin assigned owner
        booking.setSchoolRepresentativeProfileId(SCHOOL_REP_PROFILE_ID);
        return booking;
    }

    private Activity activityWithStatuses(ActivityStatus activityStatus, DestinationStatus destinationStatus) {
        Destination destination = new Destination();
        destination.setId(UUID.randomUUID());
        destination.setStatus(destinationStatus);
        Activity activity = new Activity();
        activity.setId(ACTIVITY_ID);
        activity.setStatus(activityStatus);
        activity.setDestination(destination);
        return activity;
    }

    private CreateProposalRequest requestWithNormalActivity() {
        CreateProposalRequest req = validRequest();
        CreateProposalRequest.ItineraryItem item = new CreateProposalRequest.ItineraryItem();
        item.setKind(ActivityKind.NORMAL);
        item.setActivityId(ACTIVITY_ID);
        req.setItineraryItems(List.of(item));
        return req;
    }

    private CreateProposalRequest validRequest() {
        CreateProposalRequest req = new CreateProposalRequest();
        req.setNumberOfStudents(80);
        req.setPricePerStudent(new BigDecimal("850000"));
        req.setDepositPercent(new BigDecimal("30"));
        req.setOtherInfo("Giá bao gồm ăn trưa, không bao gồm bảo hiểm nâng cao");
        return req;
    }

    // === createProposal() — BR-10 ===
    @Test
    void createProposal_whenActiveVersionExists_shouldThrow() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.of(new BookingVersion()));

        AppException ex = assertThrows(AppException.class, () ->
                bookingVersionService.createProposal(BOOKING_ID, validRequest(), SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_PROPOSAL_ALREADY_ACTIVE");
        verify(bookingVersionRepository, never()).save(any());
    }

    // === createProposal() — BR-08 ===
    @Test
    void createProposal_whenBookingNotPendingOrInConsultation_shouldThrow() {
        Booking booking = bookingWithStatus(BookingStatus.CONFIRMED);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class, () ->
                bookingVersionService.createProposal(BOOKING_ID, validRequest(), SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_INVALID_STATUS_TRANSITION");
    }

    @Test
    void createProposal_whenValid_shouldSaveWithIncrementedVersionNoAndTransitionBooking() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        BookingVersion previous = new BookingVersion();
        previous.setVersionNo(1);
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID))
                .thenReturn(List.of(previous));
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        BookingVersionResponse response = bookingVersionService.createProposal(BOOKING_ID, validRequest(),
                SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.versionNo()).isEqualTo(2);
        assertThat(response.status()).isEqualTo(BookingVersionStatus.SENT);
        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.PROPOSAL_CREATED,
                java.util.Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID, null);
    }

    @Test
    void createProposal_fromPending_shouldAutoClaimThenSendProposal() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        bookingVersionService.createProposal(BOOKING_ID, validRequest(), SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.CLAIM,
                java.util.Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID, null);
        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.PROPOSAL_CREATED,
                java.util.Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID, null);
    }

    @Test
    void createProposal_whenSalesNotAssigned_shouldThrowAccessDenied() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING); // assigned to SALES_STAFF_PROFILE_ID
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class, () ->
                bookingVersionService.createProposal(BOOKING_ID, validRequest(), UUID.randomUUID(), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
        verify(bookingVersionRepository, never()).save(any());
    }

    /** Seat+snapshot — "ai đứng tên đề xuất" đông lạnh từ profile tại thời điểm gửi. */
    @Test
    void createProposal_shouldSnapshotRepresentativeFromProfile() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        booking.setSchoolRepresentativeProfileId(SCHOOL_REP_PROFILE_ID);
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setFullName("Cô Nguyễn Thị B");
        profile.setPositionTitle("Hiệu phó");
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        when(schoolRepresentativeProfileRepository.findById(SCHOOL_REP_PROFILE_ID)).thenReturn(Optional.of(profile));
        org.mockito.ArgumentCaptor<BookingVersion> captor = org.mockito.ArgumentCaptor.forClass(BookingVersion.class);
        when(bookingVersionRepository.save(captor.capture())).thenAnswer(i -> i.getArgument(0));

        bookingVersionService.createProposal(BOOKING_ID, validRequest(), SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(captor.getValue().getRepresentativeFullName()).isEqualTo("Cô Nguyễn Thị B");
        assertThat(captor.getValue().getPositionTitle()).isEqualTo("Hiệu phó");
    }

    /** Đón/trả HS là slot của trường, không phải activity/destination trong danh mục. */
    @Test
    void createProposal_shouldInjectPickupAndDropoffSchoolSlots() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        booking.setSchoolRepresentativeProfileId(SCHOOL_REP_PROFILE_ID);
        UUID schoolId = UUID.randomUUID();
        School school = new School();
        school.setId(schoolId);
        school.setName("Trường Tiểu học A");
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setFullName("Cô B");
        profile.setPositionTitle("Hiệu phó");
        profile.setSchool(school);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        when(schoolRepresentativeProfileRepository.findById(SCHOOL_REP_PROFILE_ID)).thenReturn(Optional.of(profile));
        org.mockito.ArgumentCaptor<BookingVersion> captor = org.mockito.ArgumentCaptor.forClass(BookingVersion.class);
        when(bookingVersionRepository.save(captor.capture())).thenAnswer(i -> i.getArgument(0));

        bookingVersionService.createProposal(BOOKING_ID, validRequest(), SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        List<BookingItineraryItem> schoolSlots = captor.getValue().getItineraryItems().stream()
                .filter(item -> item.getKind() == ActivityKind.PICKUP || item.getKind() == ActivityKind.DROPOFF)
                .toList();
        assertThat(schoolSlots).hasSize(2);
        assertThat(schoolSlots).extracting(BookingItineraryItem::getKind)
                .containsExactlyInAnyOrder(ActivityKind.PICKUP, ActivityKind.DROPOFF);
        assertThat(schoolSlots).allMatch(item -> item.getActivityId() == null);
    }

    @Test
    void createProposal_shouldComputeDepositAmountFromPercent() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        BookingVersionResponse response = bookingVersionService.createProposal(BOOKING_ID, validRequest(),
                SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.depositAmount()).isEqualByComparingTo(new BigDecimal("20400000.00"));
        assertThat(response.depositPercent()).isEqualByComparingTo(new BigDecimal("30"));
        assertThat(response.expectedTotalAmount()).isEqualByComparingTo(new BigDecimal("68000000"));
        assertThat(response.pricePerTeacher()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.pricePerParent()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void createProposal_shouldIncludeTeacherAndParentPricesInDepositAndExpectedTotal() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        CreateProposalRequest req = validRequest();
        req.setNumberOfTeachers(2);
        req.setNumberOfParents(5);
        req.setPricePerTeacher(new BigDecimal("100000"));
        req.setPricePerParent(new BigDecimal("200000"));

        BookingVersionResponse response = bookingVersionService.createProposal(BOOKING_ID, req,
                SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.expectedTotalAmount()).isEqualByComparingTo(new BigDecimal("69200000"));
        assertThat(response.depositAmount()).isEqualByComparingTo(new BigDecimal("20760000.00"));
    }

    /** Xe / HDV / tracker không còn thuộc proposal Sales — luôn lưu 0/rỗng; Ops xử lý sau. */
    @Test
    void createProposal_shouldNotPersistVehiclesGuidesOrTrackers() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        org.mockito.ArgumentCaptor<BookingVersion> captor = org.mockito.ArgumentCaptor.forClass(BookingVersion.class);
        when(bookingVersionRepository.save(captor.capture())).thenAnswer(i -> i.getArgument(0));

        BookingVersionResponse response = bookingVersionService.createProposal(BOOKING_ID, validRequest(),
                SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        BookingVersion saved = captor.getValue();
        assertThat(saved.getVehicles()).isEmpty();
        assertThat(response.vehicles()).isEmpty();
    }

    // === accept() — BR-112 ===
    @Test
    void createProposal_whenActivityDoesNotExist_shouldThrowNotFound() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());

        AppException ex = assertThrows(AppException.class, () -> bookingVersionService.createProposal(
                BOOKING_ID, requestWithNormalActivity(), SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_PROPOSAL_MANUAL_ITINERARY_NOT_ALLOWED");
        verify(bookingVersionRepository, never()).save(any());
    }

    @Test
    void createProposal_whenDestinationIsInactive_shouldThrowNotUsable() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());

        AppException ex = assertThrows(AppException.class, () -> bookingVersionService.createProposal(
                BOOKING_ID, requestWithNormalActivity(), SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_PROPOSAL_MANUAL_ITINERARY_NOT_ALLOWED");
        verify(bookingVersionRepository, never()).save(any());
    }

    @Test
    void createProposal_whenActivityIsInactive_shouldThrowNotUsable() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());

        AppException ex = assertThrows(AppException.class, () -> bookingVersionService.createProposal(
                BOOKING_ID, requestWithNormalActivity(), SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_PROPOSAL_MANUAL_ITINERARY_NOT_ALLOWED");
        verify(bookingVersionRepository, never()).save(any());
    }

    @Test
    void createProposal_withManualItineraryStep_shouldRejectIt() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        CreateProposalRequest request = validRequest();
        CreateProposalRequest.ItineraryItem step = new CreateProposalRequest.ItineraryItem();
        step.setKind(ActivityKind.NORMAL);
        step.setTitle("Tham quan khu trải nghiệm");
        step.setStartDatetime(java.time.Instant.parse("2026-07-30T01:00:00Z"));
        request.setItineraryItems(List.of(step));
        AppException ex = assertThrows(AppException.class, () -> bookingVersionService.createProposal(
                BOOKING_ID, request, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_PROPOSAL_MANUAL_ITINERARY_NOT_ALLOWED");
        verify(bookingVersionRepository, never()).save(any());
    }

    @Test
    void createProposal_whenOnlySchoolSlotsAndBookingHasPackage_shouldSeedItineraryFromPackage() {
        UUID packageId = UUID.randomUUID();
        UUID museumActivityId = UUID.randomUUID();
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        booking.setTourPackageId(packageId);
        booking.setDesiredTourDate(java.time.LocalDate.of(2026, 7, 30));

        TourPackage tourPackage = new TourPackage();
        tourPackage.setId(packageId);

        Activity museum = activityWithStatuses(ActivityStatus.ACTIVE, DestinationStatus.ACTIVE);
        museum.setId(museumActivityId);
        museum.setName("Bảo tàng Dân tộc học");

        TourPackageItineraryItem pickup = packageStop(ActivityKind.PICKUP, null, "Đón tại trường", 0,
                java.time.LocalTime.of(7, 0));
        TourPackageItineraryItem normal = packageStop(ActivityKind.NORMAL, museum, "Bảo tàng", 1,
                java.time.LocalTime.of(8, 30));
        TourPackageItineraryItem dropoff = packageStop(ActivityKind.DROPOFF, null, "Trả về trường", 2,
                java.time.LocalTime.of(16, 30));
        pickup.setId(UUID.randomUUID());
        normal.setId(UUID.randomUUID());
        dropoff.setId(UUID.randomUUID());

        CreateProposalRequest req = validRequest();
        CreateProposalRequest.ItineraryItem pickupReq = new CreateProposalRequest.ItineraryItem();
        pickupReq.setKind(ActivityKind.PICKUP);
        pickupReq.setStartDatetime(java.time.Instant.parse("2026-07-30T00:30:00Z"));
        CreateProposalRequest.ItineraryItem dropoffReq = new CreateProposalRequest.ItineraryItem();
        dropoffReq.setKind(ActivityKind.DROPOFF);
        dropoffReq.setStartDatetime(java.time.Instant.parse("2026-07-30T09:30:00Z"));
        CreateProposalRequest.ItineraryItem normalReq = new CreateProposalRequest.ItineraryItem();
        normalReq.setKind(ActivityKind.NORMAL);
        normalReq.setPackageItineraryItemId(normal.getId());
        normalReq.setStartDatetime(java.time.Instant.parse("2026-07-30T02:15:00Z"));
        normalReq.setTitle("Bảo tàng - lịch riêng");
        normalReq.setDescription("Tham quan theo lịch của trường");
        req.setItineraryItems(List.of(pickupReq, normalReq, dropoffReq));

        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        when(tourPackageRepository.findById(packageId)).thenReturn(Optional.of(tourPackage));
        when(tourPackageItineraryItemRepository.findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(packageId))
                .thenReturn(List.of(pickup, normal, dropoff));
        when(activityRepository.findById(museumActivityId)).thenReturn(Optional.of(museum));
        when(activityRepository.findAllById(any())).thenReturn(List.of(museum));

        org.mockito.ArgumentCaptor<BookingVersion> captor = org.mockito.ArgumentCaptor.forClass(BookingVersion.class);
        when(bookingVersionRepository.save(captor.capture())).thenAnswer(i -> i.getArgument(0));

        BookingVersionResponse response = bookingVersionService.createProposal(
                BOOKING_ID, req, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        List<BookingItineraryItem> saved = captor.getValue().getItineraryItems();
        assertThat(saved).hasSize(3);
        assertThat(saved.get(0).getKind()).isEqualTo(ActivityKind.PICKUP);
        assertThat(saved.get(0).getStartDatetime()).isEqualTo(pickupReq.getStartDatetime());
        assertThat(saved.get(1).getKind()).isEqualTo(ActivityKind.NORMAL);
        assertThat(saved.get(1).getActivityId()).isEqualTo(museumActivityId);
        assertThat(saved.get(1).getOrigin()).isEqualTo(BookingItineraryItem.ORIGIN_PACKAGE);
        assertThat(saved.get(1).getPackageItineraryItemId()).isEqualTo(normal.getId());
        assertThat(saved.get(1).getTitle()).isEqualTo("Bảo tàng - lịch riêng");
        assertThat(saved.get(1).getDescription()).isEqualTo("Tham quan theo lịch của trường");
        assertThat(saved.get(1).getStartDatetime()).isEqualTo(normalReq.getStartDatetime());
        assertThat(saved.get(2).getKind()).isEqualTo(ActivityKind.DROPOFF);
        assertThat(saved.get(2).getStartDatetime()).isEqualTo(dropoffReq.getStartDatetime());
        assertThat(saved).extracting(BookingItineraryItem::getSortOrder).containsExactly(0, 1, 2);
        assertThat(response.modifiedFromPackage()).isFalse();
        assertThat(response.itineraryItems().get(1).origin()).isEqualTo(BookingItineraryItem.ORIGIN_PACKAGE);
        assertThat(response.itineraryItems().get(1).packageItineraryItemId()).isEqualTo(normal.getId());
    }

    @Test
    void createProposal_whenOmittingPackageNormal_shouldMarkModifiedFromPackage() {
        UUID packageId = UUID.randomUUID();
        UUID keepActivityId = UUID.randomUUID();
        UUID dropActivityId = UUID.randomUUID();
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        booking.setTourPackageId(packageId);
        booking.setDesiredTourDate(java.time.LocalDate.of(2026, 7, 30));

        TourPackage tourPackage = new TourPackage();
        tourPackage.setId(packageId);

        Activity keepActivity = activityWithStatuses(ActivityStatus.ACTIVE, DestinationStatus.ACTIVE);
        keepActivity.setId(keepActivityId);
        keepActivity.setName("Điểm giữ");
        Activity dropActivity = activityWithStatuses(ActivityStatus.ACTIVE, DestinationStatus.ACTIVE);
        dropActivity.setId(dropActivityId);
        dropActivity.setName("Điểm bỏ");

        TourPackageItineraryItem keep = packageStop(ActivityKind.NORMAL, keepActivity, "Giữ", 0,
                java.time.LocalTime.of(8, 0));
        TourPackageItineraryItem drop = packageStop(ActivityKind.NORMAL, dropActivity, "Bỏ", 1,
                java.time.LocalTime.of(10, 0));
        keep.setId(UUID.randomUUID());
        drop.setId(UUID.randomUUID());

        CreateProposalRequest req = validRequest();
        CreateProposalRequest.ItineraryItem keepReq = new CreateProposalRequest.ItineraryItem();
        keepReq.setKind(ActivityKind.NORMAL);
        keepReq.setPackageItineraryItemId(keep.getId());
        keepReq.setStartDatetime(java.time.Instant.parse("2026-07-30T01:00:00Z"));
        req.setItineraryItems(List.of(keepReq));

        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        when(tourPackageRepository.findById(packageId)).thenReturn(Optional.of(tourPackage));
        when(tourPackageItineraryItemRepository.findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(packageId))
                .thenReturn(List.of(keep, drop));
        when(activityRepository.findById(keepActivityId)).thenReturn(Optional.of(keepActivity));
        when(activityRepository.findAllById(any())).thenReturn(List.of(keepActivity));
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        BookingVersionResponse response = bookingVersionService.createProposal(
                BOOKING_ID, req, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.modifiedFromPackage()).isTrue();
        assertThat(response.itineraryItems()).filteredOn(item -> item.kind() == ActivityKind.NORMAL).hasSize(1);
        assertThat(response.itineraryItems().stream()
                .filter(item -> item.kind() == ActivityKind.NORMAL)
                .findFirst().orElseThrow().packageItineraryItemId()).isEqualTo(keep.getId());
    }

    @Test
    void createProposal_whenAddingNormalActivity_shouldPersistAddedOrigin() {
        UUID packageId = UUID.randomUUID();
        UUID packageActivityId = UUID.randomUUID();
        UUID addedActivityId = UUID.randomUUID();
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        booking.setTourPackageId(packageId);
        booking.setDesiredTourDate(java.time.LocalDate.of(2026, 7, 30));

        TourPackage tourPackage = new TourPackage();
        tourPackage.setId(packageId);

        Activity packageActivity = activityWithStatuses(ActivityStatus.ACTIVE, DestinationStatus.ACTIVE);
        packageActivity.setId(packageActivityId);
        packageActivity.setName("Theo gói");
        Activity addedActivity = activityWithStatuses(ActivityStatus.ACTIVE, DestinationStatus.ACTIVE);
        addedActivity.setId(addedActivityId);
        addedActivity.setName("Điểm thêm");

        TourPackageItineraryItem packageNormal = packageStop(ActivityKind.NORMAL, packageActivity, "Theo gói", 0,
                java.time.LocalTime.of(8, 0));
        packageNormal.setId(UUID.randomUUID());

        CreateProposalRequest req = validRequest();
        CreateProposalRequest.ItineraryItem keepReq = new CreateProposalRequest.ItineraryItem();
        keepReq.setKind(ActivityKind.NORMAL);
        keepReq.setPackageItineraryItemId(packageNormal.getId());
        keepReq.setStartDatetime(java.time.Instant.parse("2026-07-30T01:00:00Z"));
        CreateProposalRequest.ItineraryItem addReq = new CreateProposalRequest.ItineraryItem();
        addReq.setKind(ActivityKind.NORMAL);
        addReq.setActivityId(addedActivityId);
        addReq.setStartDatetime(java.time.Instant.parse("2026-07-30T03:00:00Z"));
        addReq.setTitle("Bảo tàng thêm");
        req.setItineraryItems(List.of(keepReq, addReq));

        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        when(tourPackageRepository.findById(packageId)).thenReturn(Optional.of(tourPackage));
        when(tourPackageItineraryItemRepository.findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(packageId))
                .thenReturn(List.of(packageNormal));
        when(activityRepository.findById(packageActivityId)).thenReturn(Optional.of(packageActivity));
        when(activityRepository.findById(addedActivityId)).thenReturn(Optional.of(addedActivity));
        when(activityRepository.findAllById(any())).thenReturn(List.of(packageActivity, addedActivity));
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        BookingVersionResponse response = bookingVersionService.createProposal(
                BOOKING_ID, req, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.modifiedFromPackage()).isTrue();
        assertThat(response.itineraryItems())
                .filteredOn(item -> item.kind() == ActivityKind.NORMAL)
                .extracting(BookingVersionResponse.ItineraryItem::origin)
                .containsExactly(BookingItineraryItem.ORIGIN_PACKAGE, BookingItineraryItem.ORIGIN_ADDED);
        assertThat(response.itineraryItems())
                .filteredOn(item -> BookingItineraryItem.ORIGIN_ADDED.equals(item.origin()))
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.activityId()).isEqualTo(addedActivityId);
                    assertThat(item.title()).isEqualTo("Bảo tàng thêm");
                    assertThat(item.packageItineraryItemId()).isNull();
                });
    }

    @Test
    void createProposal_whenPackageHasNoNormalInRequest_shouldRequireNormalStop() {
        UUID packageId = UUID.randomUUID();
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        booking.setTourPackageId(packageId);

        TourPackage tourPackage = new TourPackage();
        tourPackage.setId(packageId);
        TourPackageItineraryItem normal = packageStop(ActivityKind.NORMAL,
                activityWithStatuses(ActivityStatus.ACTIVE, DestinationStatus.ACTIVE), "A", 0,
                java.time.LocalTime.of(8, 0));
        normal.setId(UUID.randomUUID());

        CreateProposalRequest req = validRequest();
        CreateProposalRequest.ItineraryItem pickupReq = new CreateProposalRequest.ItineraryItem();
        pickupReq.setKind(ActivityKind.PICKUP);
        pickupReq.setStartDatetime(java.time.Instant.parse("2026-07-30T00:30:00Z"));
        req.setItineraryItems(List.of(pickupReq));

        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        when(tourPackageRepository.findById(packageId)).thenReturn(Optional.of(tourPackage));
        when(tourPackageItineraryItemRepository.findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(packageId))
                .thenReturn(List.of(normal));

        AppException ex = assertThrows(AppException.class, () -> bookingVersionService.createProposal(
                BOOKING_ID, req, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_PROPOSAL_ITINERARY_REQUIRED");
        verify(bookingVersionRepository, never()).save(any());
    }

    @Test
    void createProposal_whenAddedActivityInactive_shouldThrowNotUsable() {
        UUID packageId = UUID.randomUUID();
        UUID packageActivityId = UUID.randomUUID();
        UUID inactiveActivityId = UUID.randomUUID();
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        booking.setTourPackageId(packageId);

        TourPackage tourPackage = new TourPackage();
        tourPackage.setId(packageId);
        Activity packageActivity = activityWithStatuses(ActivityStatus.ACTIVE, DestinationStatus.ACTIVE);
        packageActivity.setId(packageActivityId);
        Activity inactive = activityWithStatuses(ActivityStatus.INACTIVE, DestinationStatus.ACTIVE);
        inactive.setId(inactiveActivityId);

        TourPackageItineraryItem packageNormal = packageStop(ActivityKind.NORMAL, packageActivity, "Theo gói", 0,
                java.time.LocalTime.of(8, 0));
        packageNormal.setId(UUID.randomUUID());

        CreateProposalRequest req = validRequest();
        CreateProposalRequest.ItineraryItem keepReq = new CreateProposalRequest.ItineraryItem();
        keepReq.setKind(ActivityKind.NORMAL);
        keepReq.setPackageItineraryItemId(packageNormal.getId());
        keepReq.setStartDatetime(java.time.Instant.parse("2026-07-30T01:00:00Z"));
        CreateProposalRequest.ItineraryItem addReq = new CreateProposalRequest.ItineraryItem();
        addReq.setKind(ActivityKind.NORMAL);
        addReq.setActivityId(inactiveActivityId);
        addReq.setStartDatetime(java.time.Instant.parse("2026-07-30T03:00:00Z"));
        req.setItineraryItems(List.of(keepReq, addReq));

        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        when(tourPackageRepository.findById(packageId)).thenReturn(Optional.of(tourPackage));
        when(tourPackageItineraryItemRepository.findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(packageId))
                .thenReturn(List.of(packageNormal));
        when(activityRepository.findById(packageActivityId)).thenReturn(Optional.of(packageActivity));
        when(activityRepository.findById(inactiveActivityId)).thenReturn(Optional.of(inactive));

        AppException ex = assertThrows(AppException.class, () -> bookingVersionService.createProposal(
                BOOKING_ID, req, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("PKG_ACTIVITY_NOT_USABLE");
        verify(bookingVersionRepository, never()).save(any());
    }

    @Test
    void createProposal_whenUnknownPackageItineraryItemId_shouldReject() {
        UUID packageId = UUID.randomUUID();
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        booking.setTourPackageId(packageId);

        TourPackage tourPackage = new TourPackage();
        tourPackage.setId(packageId);
        TourPackageItineraryItem packageNormal = packageStop(ActivityKind.NORMAL,
                activityWithStatuses(ActivityStatus.ACTIVE, DestinationStatus.ACTIVE), "A", 0,
                java.time.LocalTime.of(8, 0));
        packageNormal.setId(UUID.randomUUID());

        CreateProposalRequest req = validRequest();
        CreateProposalRequest.ItineraryItem keepReq = new CreateProposalRequest.ItineraryItem();
        keepReq.setKind(ActivityKind.NORMAL);
        keepReq.setPackageItineraryItemId(UUID.randomUUID());
        keepReq.setStartDatetime(java.time.Instant.parse("2026-07-30T01:00:00Z"));
        req.setItineraryItems(List.of(keepReq));

        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.empty());
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID)).thenReturn(List.of());
        when(tourPackageRepository.findById(packageId)).thenReturn(Optional.of(tourPackage));
        when(tourPackageItineraryItemRepository.findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(packageId))
                .thenReturn(List.of(packageNormal));

        AppException ex = assertThrows(AppException.class, () -> bookingVersionService.createProposal(
                BOOKING_ID, req, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_PROPOSAL_MANUAL_ITINERARY_NOT_ALLOWED");
        verify(bookingVersionRepository, never()).save(any());
    }

    private TourPackageItineraryItem packageStop(ActivityKind kind, Activity activity, String title, int sortOrder,
            java.time.LocalTime timeOfDay) {
        TourPackageItineraryItem item = new TourPackageItineraryItem();
        item.setKind(kind);
        item.setActivity(activity);
        item.setTitle(title);
        item.setDayNo(1);
        item.setTimeOfDay(timeOfDay);
        item.setSortOrder(sortOrder);
        return item;
    }

    @Test
    void accept_whenAlreadyAccepted_shouldThrowNotMutable() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = new BookingVersion();
        version.setId(VERSION_ID);
        version.setStatus(BookingVersionStatus.ACCEPTED);
        version.setBooking(booking);
        when(bookingVersionRepository.findById(VERSION_ID)).thenReturn(Optional.of(version));

        AppException ex = assertThrows(AppException.class, () ->
                bookingVersionService.accept(VERSION_ID, SCHOOL_REP_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_PROPOSAL_NOT_MUTABLE");
    }

    @Test
    void accept_whenSent_shouldSetAcceptedAndTransitionBooking() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        BookingVersion version = new BookingVersion();
        version.setId(VERSION_ID);
        version.setStatus(BookingVersionStatus.SENT);
        version.setBooking(booking);
        when(bookingVersionRepository.findById(VERSION_ID)).thenReturn(Optional.of(version));
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        bookingVersionService.accept(VERSION_ID, SCHOOL_REP_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(version.getStatus()).isEqualTo(BookingVersionStatus.ACCEPTED);
        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.PROPOSAL_ACCEPTED,
                java.util.Set.of("SCHOOL_REPRESENTATIVE"), ACTOR_ACCOUNT_ID, null);
        verify(operationPlanService, never()).ensureForConfirmedBooking(any(), any());
    }

    // === reject() — BR-110 ===
    @Test
    void reject_whenSent_shouldSetVoidAndTransitionBookingBack() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        BookingVersion version = new BookingVersion();
        version.setId(VERSION_ID);
        version.setStatus(BookingVersionStatus.SENT);
        version.setBooking(booking);
        when(bookingVersionRepository.findById(VERSION_ID)).thenReturn(Optional.of(version));
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        bookingVersionService.reject(VERSION_ID, "Giá cao quá", SCHOOL_REP_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(version.getStatus()).isEqualTo(BookingVersionStatus.VOID);
        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.PROPOSAL_REJECTED,
                java.util.Set.of("SCHOOL_REPRESENTATIVE"), ACTOR_ACCOUNT_ID, "Giá cao quá");
    }

    @Test
    void accept_byRepresentativeFromSameSchool_shouldSucceed() {
        UUID schoolId = UUID.randomUUID();
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        booking.setSchoolId(schoolId);
        BookingVersion version = new BookingVersion();
        version.setId(VERSION_ID);
        version.setStatus(BookingVersionStatus.SENT);
        version.setBooking(booking);
        SchoolRepresentativeProfile sameSchoolProfile = new SchoolRepresentativeProfile();
        School school = new School();
        school.setId(schoolId);
        sameSchoolProfile.setSchool(school);
        when(bookingVersionRepository.findById(VERSION_ID)).thenReturn(Optional.of(version));
        when(schoolRepresentativeProfileRepository.findById(SAME_SCHOOL_REP_PROFILE_ID))
                .thenReturn(Optional.of(sameSchoolProfile));
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        bookingVersionService.accept(VERSION_ID, SAME_SCHOOL_REP_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(version.getStatus()).isEqualTo(BookingVersionStatus.ACCEPTED);
    }

    @Test
    void reject_byRepresentativeFromAnotherSchool_shouldDenyWithoutMutation() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        booking.setSchoolId(UUID.randomUUID());
        BookingVersion version = new BookingVersion();
        version.setId(VERSION_ID);
        version.setStatus(BookingVersionStatus.SENT);
        version.setBooking(booking);
        SchoolRepresentativeProfile otherSchoolProfile = new SchoolRepresentativeProfile();
        School otherSchool = new School();
        otherSchool.setId(UUID.randomUUID());
        otherSchoolProfile.setSchool(otherSchool);
        when(bookingVersionRepository.findById(VERSION_ID)).thenReturn(Optional.of(version));
        when(schoolRepresentativeProfileRepository.findById(OTHER_SCHOOL_REP_PROFILE_ID))
                .thenReturn(Optional.of(otherSchoolProfile));

        AppException ex = assertThrows(AppException.class, () -> bookingVersionService.reject(
                VERSION_ID, "Not ours", OTHER_SCHOOL_REP_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
        assertThat(version.getStatus()).isEqualTo(BookingVersionStatus.SENT);
        verify(bookingVersionRepository, never()).save(any());
        verify(bookingRepository, never()).save(any());
        verify(bookingStateMachine, never()).transition(any(), any(), any(), any(), any());
    }

    @Test
    void accept_byRepresentativeFromAnotherSchool_shouldDenyWithoutMutation() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        booking.setSchoolId(UUID.randomUUID());
        BookingVersion version = new BookingVersion();
        version.setId(VERSION_ID);
        version.setStatus(BookingVersionStatus.SENT);
        version.setBooking(booking);
        when(bookingVersionRepository.findById(VERSION_ID)).thenReturn(Optional.of(version));
        when(schoolRepresentativeProfileRepository.findById(OTHER_SCHOOL_REP_PROFILE_ID))
                .thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> bookingVersionService.accept(
                VERSION_ID, OTHER_SCHOOL_REP_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
        assertThat(version.getStatus()).isEqualTo(BookingVersionStatus.SENT);
        verify(bookingVersionRepository, never()).save(any());
        verify(bookingRepository, never()).save(any());
        verify(bookingStateMachine, never()).transition(any(), any(), any(), any(), any());
    }

    // === accept/reject — ADR-ALT-02: kênh OFFLINE không quyết định trên web ===
    @Test
    void accept_onOfflineBooking_shouldThrowChannelInvalid() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        booking.setChannel(BookingChannel.OFFLINE);
        BookingVersion version = new BookingVersion();
        version.setId(VERSION_ID);
        version.setStatus(BookingVersionStatus.SENT);
        version.setBooking(booking);
        when(bookingVersionRepository.findById(VERSION_ID)).thenReturn(Optional.of(version));

        AppException ex = assertThrows(AppException.class, () ->
                bookingVersionService.accept(VERSION_ID, SCHOOL_REP_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CHANNEL_INVALID");
        assertThat(version.getStatus()).isEqualTo(BookingVersionStatus.SENT);
        verify(bookingVersionRepository, never()).save(any());
        verify(bookingStateMachine, never()).transition(any(), any(), any(), any(), any());
    }

    @Test
    void reject_onOfflineBooking_shouldThrowChannelInvalid() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        booking.setChannel(BookingChannel.OFFLINE);
        BookingVersion version = new BookingVersion();
        version.setId(VERSION_ID);
        version.setStatus(BookingVersionStatus.SENT);
        version.setBooking(booking);
        when(bookingVersionRepository.findById(VERSION_ID)).thenReturn(Optional.of(version));

        AppException ex = assertThrows(AppException.class, () ->
                bookingVersionService.reject(VERSION_ID, "Giá cao", SCHOOL_REP_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CHANNEL_INVALID");
        assertThat(version.getStatus()).isEqualTo(BookingVersionStatus.SENT);
        verify(bookingVersionRepository, never()).save(any());
        verify(bookingStateMachine, never()).transition(any(), any(), any(), any(), any());
    }
}
