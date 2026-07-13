package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.BookingResponse;
import com.ventourkids.features.booking.dto.CreateBookingRequest;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.repository.BookingItineraryItemRepository;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingStatusHistoryRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceImplTest {

    private static final UUID SCHOOL_REP_PROFILE_ID = UUID.randomUUID();
    private static final UUID SALES_STAFF_PROFILE_ID = UUID.randomUUID();
    private static final UUID OTHER_SALES_STAFF_PROFILE_ID = UUID.randomUUID();
    private static final UUID TOUR_MANAGER_PROFILE_ID = UUID.randomUUID();
    private static final UUID TOUR_PACKAGE_ID = UUID.randomUUID();
    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final UUID ACTOR_ACCOUNT_ID = UUID.randomUUID();

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private BookingVersionRepository bookingVersionRepository;
    @Mock
    private ContractRepository contractRepository;
    @Mock
    private BookingStateMachine bookingStateMachine;
    @Mock
    private BookingStatusHistoryRepository bookingStatusHistoryRepository;
    @Mock
    private BookingItineraryItemRepository bookingItineraryItemRepository;
    @Mock
    private SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    @Mock
    private ActivityRepository activityRepository;
    @Mock
    private OperationPlanService operationPlanService;

    private BookingService bookingService;

    @BeforeEach
    void setUp() {
        bookingService = new BookingServiceImpl(bookingRepository, bookingVersionRepository,
                contractRepository, bookingStateMachine, bookingStatusHistoryRepository,
                bookingItineraryItemRepository, schoolRepresentativeProfileRepository, activityRepository,
                operationPlanService);
    }

    private CreateBookingRequest validCreateRequest() {
        CreateBookingRequest req = new CreateBookingRequest();
        req.setTourPackageId(TOUR_PACKAGE_ID);
        req.setExpectedStudentCount(80);
        req.setTargetGrade("Lớp 4");
        req.setDesiredTourDate(LocalDate.now().plusMonths(2));
        return req;
    }

    private Booking bookingWithStatus(BookingStatus status) {
        Booking booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setSchoolRepresentativeProfileId(SCHOOL_REP_PROFILE_ID);
        booking.setSalesStaffProfileId(SALES_STAFF_PROFILE_ID);
        booking.setStatus(status);
        booking.setExpectedStudentCount(80);
        booking.setDesiredTourDate(LocalDate.now().plusMonths(2));
        return booking;
    }

    // === create() — BR-02 ===
    @Test
    void create_withSchoolRepresentativeRole_shouldPersistAndSubmit() {
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        BookingResponse response = bookingService.create(validCreateRequest(), SCHOOL_REP_PROFILE_ID,
                "SCHOOL_REPRESENTATIVE", ACTOR_ACCOUNT_ID);

        assertThat(response.schoolRepresentativeProfileId()).isEqualTo(SCHOOL_REP_PROFILE_ID);
        assertThat(response.tourPackageId()).isEqualTo(TOUR_PACKAGE_ID);
    }

    @Test
    void create_withTourManagerRole_shouldThrowAccessDenied() {
        AppException ex = assertThrows(AppException.class, () ->
                bookingService.create(validCreateRequest(), TOUR_MANAGER_PROFILE_ID, "TOUR_MANAGER", ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    // === claim() ===
    @Test
    void claim_shouldAssignSalesStaffAndTransition() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        booking.setSalesStaffProfileId(null);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        BookingResponse response = bookingService.claim(BOOKING_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.salesStaffProfileId()).isEqualTo(SALES_STAFF_PROFILE_ID);
        assertThat(booking.getSalesStaffProfileId()).isEqualTo(SALES_STAFF_PROFILE_ID);
    }

    @Test
    void claim_whenBookingNotFound_shouldThrowNotFound() {
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.claim(BOOKING_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_BOOKING_NOT_FOUND");
    }

    // === confirm() — BR-13 ===
    @Test
    void confirm_whenActiveVersionHasNoApprovedContract_shouldThrow() {
        Booking booking = bookingWithStatus(BookingStatus.CONTRACT_APPROVED);
        BookingVersion version = new BookingVersion();
        version.setId(UUID.randomUUID());
        version.setStatus(BookingVersionStatus.ACCEPTED);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID))
                .thenReturn(List.of(version));
        when(contractRepository.findByBookingVersion_Id(version.getId())).thenReturn(List.of());

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.confirm(BOOKING_ID, TOUR_MANAGER_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_NOT_APPROVED");
    }

    @Test
    void confirm_whenActiveVersionHasApprovedContract_shouldTransitionAndEnsureOperationPlan() {
        Booking booking = bookingWithStatus(BookingStatus.CONTRACT_APPROVED);
        BookingVersion version = new BookingVersion();
        version.setId(UUID.randomUUID());
        version.setStatus(BookingVersionStatus.ACCEPTED);
        Contract approvedContract = new Contract();
        approvedContract.setStatus(ContractStatus.APPROVED);

        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID))
                .thenReturn(List.of(version));
        when(contractRepository.findByBookingVersion_Id(version.getId())).thenReturn(List.of(approvedContract));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        bookingService.confirm(BOOKING_ID, TOUR_MANAGER_PROFILE_ID, ACTOR_ACCOUNT_ID);

        org.mockito.Mockito.verify(bookingStateMachine).transition(
                booking, BookingTransitionEvent.TOUR_CONFIRMED, Set.of("TOUR_MANAGER"), ACTOR_ACCOUNT_ID, null);
        org.mockito.Mockito.verify(operationPlanService).ensureForConfirmedBooking(BOOKING_ID, version.getId());
    }

    @Test
    void confirm_whenActiveVersionHasNoApprovedContract_shouldNotEnsureOperationPlan() {
        Booking booking = bookingWithStatus(BookingStatus.CONTRACT_APPROVED);
        BookingVersion version = new BookingVersion();
        version.setId(UUID.randomUUID());
        version.setStatus(BookingVersionStatus.ACCEPTED);
        Contract draftContract = new Contract();
        draftContract.setStatus(ContractStatus.DRAFT);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(BOOKING_ID))
                .thenReturn(List.of(version));
        when(contractRepository.findByBookingVersion_Id(version.getId())).thenReturn(List.of(draftContract));

        assertThrows(AppException.class, () ->
                bookingService.confirm(BOOKING_ID, TOUR_MANAGER_PROFILE_ID, ACTOR_ACCOUNT_ID));

        org.mockito.Mockito.verify(operationPlanService, never()).ensureForConfirmedBooking(any(), any());
    }

    // === findById() — BR-49 ownership ===
    @Test
    void findById_withUnassignedSalesStaff_shouldThrowAccessDenied() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.findById(BOOKING_ID, OTHER_SALES_STAFF_PROFILE_ID, Set.of("SALES_STAFF")));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
    }

    @Test
    void findById_withSalesStaffOnUnclaimedBooking_shouldReturnBooking() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        booking.setSalesStaffProfileId(null);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        BookingResponse response = bookingService.findById(BOOKING_ID, OTHER_SALES_STAFF_PROFILE_ID,
                Set.of("SALES_STAFF"));

        assertThat(response.id()).isEqualTo(BOOKING_ID);
    }

    @Test
    void findById_withOwningSchoolRep_shouldReturnBooking() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        BookingResponse response = bookingService.findById(BOOKING_ID, SCHOOL_REP_PROFILE_ID,
                Set.of("SCHOOL_REPRESENTATIVE"));

        assertThat(response.id()).isEqualTo(BOOKING_ID);
    }

    @Test
    void findById_withTourManager_shouldReturnBookingRegardlessOfOwnership() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        BookingResponse response = bookingService.findById(BOOKING_ID, TOUR_MANAGER_PROFILE_ID,
                Set.of("TOUR_MANAGER"));

        assertThat(response.id()).isEqualTo(BOOKING_ID);
    }

    // === findAll() — Sales Staff queue must include unclaimed bookings, not just their own ===
    @Test
    void findAll_withSalesStaff_shouldQueryClaimedByMeOrUnclaimed() {
        when(bookingRepository.findBySalesStaffProfileIdOrUnclaimed(SALES_STAFF_PROFILE_ID))
                .thenReturn(List.of(bookingWithStatus(BookingStatus.PENDING)));

        List<BookingResponse> result = bookingService.findAll(SALES_STAFF_PROFILE_ID, Set.of("SALES_STAFF"));

        assertThat(result).hasSize(1);
        org.mockito.Mockito.verify(bookingRepository).findBySalesStaffProfileIdOrUnclaimed(SALES_STAFF_PROFILE_ID);
        org.mockito.Mockito.verify(bookingRepository, never()).findBySalesStaffProfileId(any());
    }
}
