package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.BookingResponse;
import com.ventourkids.features.booking.dto.CreateBookingRequest;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.ProposalDecisionSource;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingTransferHistoryRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.SalesStaffProfile;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.entity.TourOperatorStaffProfile;
import com.ventourkids.features.identity.repository.SalesStaffProfileRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.identity.repository.TourOperatorStaffProfileRepository;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
    private BookingStateMachine bookingStateMachine;
    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    @Mock
    private SalesStaffProfileRepository salesStaffProfileRepository;
    @Mock
    private TourOperatorStaffProfileRepository tourOperatorStaffProfileRepository;
    @Mock
    private OperationPlanRepository operationPlanRepository;
    @Mock
    private ActivityRepository activityRepository;
    @Mock
    private TourPackageRepository tourPackageRepository;
    @Mock
    private BookingTransferHistoryRepository bookingTransferHistoryRepository;
    @Mock
    private ApplicationEventPublisher applicationEventPublisher;
    @Mock
    private ContractRepository contractRepository;

    private BookingAssignmentService bookingAssignmentService;
    private BookingService bookingService;

    @BeforeEach
    void setUp() {
        bookingAssignmentService = new BookingAssignmentService(
                salesStaffProfileRepository, bookingRepository,
                bookingTransferHistoryRepository, applicationEventPublisher, bookingStateMachine);
        bookingService = new BookingServiceImpl(bookingRepository, bookingTransferHistoryRepository,
                bookingVersionRepository, bookingStateMachine, auditLogRepository,
                schoolRepresentativeProfileRepository, salesStaffProfileRepository,
                tourOperatorStaffProfileRepository, operationPlanRepository, activityRepository,
                tourPackageRepository, bookingAssignmentService, contractRepository);

        TourPackage publishedPackage = packageWithCapacity(40, 120);
        org.mockito.Mockito.lenient()
                .when(tourPackageRepository.findByIdAndStatus(TOUR_PACKAGE_ID, TourPackageStatus.PUBLISHED))
                .thenReturn(Optional.of(publishedPackage));
        // ADR-ALT-ASSIGN: Auto-assign pool returns empty by default in unit tests
        // (no Sales candidates mocked). Tests that need a specific sale to be assigned
        // should override this per-test.
        org.mockito.Mockito.lenient()
                .when(salesStaffProfileRepository.findAllActiveSortedByWorkload(any()))
                .thenReturn(List.of());
    }

    private TourPackage packageWithCapacity(Integer minCapacity, Integer maxCapacity) {
        TourPackage tourPackage = new TourPackage();
        tourPackage.setId(TOUR_PACKAGE_ID);
        tourPackage.setStatus(TourPackageStatus.PUBLISHED);
        tourPackage.setMinCapacity(minCapacity);
        tourPackage.setMaxCapacity(maxCapacity);
        return tourPackage;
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

    private SalesStaffProfile activeSales(UUID profileId, String fullName) {
        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setFullName(fullName);
        account.setEmail("sale@test.vn");
        account.setStatus(AccountStatus.ACTIVE);
        SalesStaffProfile profile = new SalesStaffProfile();
        profile.setId(profileId);
        profile.setAccount(account);
        return profile;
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

    @Test
    void create_withoutTourPackage_shouldPersist() {
        CreateBookingRequest req = validCreateRequest();
        req.setTourPackageId(null);
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        BookingResponse response = bookingService.create(req, SCHOOL_REP_PROFILE_ID,
                "SCHOOL_REPRESENTATIVE", ACTOR_ACCOUNT_ID);

        assertThat(response.tourPackageId()).isNull();
        org.mockito.Mockito.verify(tourPackageRepository, org.mockito.Mockito.never())
                .findByIdAndStatus(any(), any());
    }

    @Test
    void create_whenTourPackageIsMissingOrNotPublished_shouldThrowNotFound() {
        when(tourPackageRepository.findByIdAndStatus(TOUR_PACKAGE_ID, TourPackageStatus.PUBLISHED))
                .thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.create(validCreateRequest(), SCHOOL_REP_PROFILE_ID,
                        "SCHOOL_REPRESENTATIVE", ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("PKG_TOURPACKAGE_NOT_FOUND");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        org.mockito.Mockito.verify(bookingRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void create_whenStudentCountOutsidePackageCapacity_shouldStillSucceed() {
        // min/maxCapacity trên gói chỉ mang tính tham khảo — không chặn tạo booking.
        when(tourPackageRepository.findByIdAndStatus(TOUR_PACKAGE_ID, TourPackageStatus.PUBLISHED))
                .thenReturn(Optional.of(packageWithCapacity(81, 120)));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        BookingResponse response = bookingService.create(validCreateRequest(), SCHOOL_REP_PROFILE_ID,
                "SCHOOL_REPRESENTATIVE", ACTOR_ACCOUNT_ID);

        assertThat(response.expectedStudentCount()).isEqualTo(80);
    }

    @Test
    void create_withOpenCapacityBounds_shouldSucceedWithoutEnforcingMax() {
        when(tourPackageRepository.findByIdAndStatus(TOUR_PACKAGE_ID, TourPackageStatus.PUBLISHED))
                .thenReturn(Optional.of(packageWithCapacity(null, 80)));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        BookingResponse response = bookingService.create(validCreateRequest(), SCHOOL_REP_PROFILE_ID,
                "SCHOOL_REPRESENTATIVE", ACTOR_ACCOUNT_ID);

        assertThat(response.expectedStudentCount()).isEqualTo(80);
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
    void claim_whenAlreadyOwned_shouldThrowAlreadyClaimed() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        booking.setSalesStaffProfileId(OTHER_SALES_STAFF_PROFILE_ID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.claim(BOOKING_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_ALREADY_CLAIMED");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void claim_whenBookingNotFound_shouldThrowNotFound() {
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.claim(BOOKING_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_BOOKING_NOT_FOUND");
    }

    // === assign() — Tour Manager gán sales ===
    @Test
    void assign_asTourManager_shouldAssignSalesAndTransition() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        booking.setSalesStaffProfileId(null);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(salesStaffProfileRepository.findById(SALES_STAFF_PROFILE_ID))
                .thenReturn(Optional.of(activeSales(SALES_STAFF_PROFILE_ID, "Sale A")));

        BookingResponse response = bookingService.assign(BOOKING_ID, SALES_STAFF_PROFILE_ID,
                Set.of("TOUR_MANAGER"), ACTOR_ACCOUNT_ID);

        assertThat(response.salesStaffProfileId()).isEqualTo(SALES_STAFF_PROFILE_ID);
        assertThat(booking.getSalesStaffProfileId()).isEqualTo(SALES_STAFF_PROFILE_ID);
    }

    @Test
    void assign_asSalesStaff_shouldThrowAccessDenied() {
        AppException ex = assertThrows(AppException.class, () ->
                bookingService.assign(BOOKING_ID, SALES_STAFF_PROFILE_ID,
                        Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void assign_whenAlreadyOwned_shouldThrowAlreadyClaimed() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        booking.setSalesStaffProfileId(OTHER_SALES_STAFF_PROFILE_ID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(salesStaffProfileRepository.findById(SALES_STAFF_PROFILE_ID))
                .thenReturn(Optional.of(activeSales(SALES_STAFF_PROFILE_ID, "Sale A")));

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.assign(BOOKING_ID, SALES_STAFF_PROFILE_ID,
                        Set.of("TOUR_MANAGER"), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_ALREADY_CLAIMED");
    }

    @Test
    void assign_whenSalesNotFound_shouldThrowNotFound() {
        when(salesStaffProfileRepository.findById(SALES_STAFF_PROFILE_ID)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.assign(BOOKING_ID, SALES_STAFF_PROFILE_ID,
                        Set.of("TOUR_MANAGER"), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_SALES_NOT_FOUND");
    }

    @Test
    void listAssignableSalesStaff_asTourManager_shouldReturnActiveSales() {
        when(salesStaffProfileRepository.findAllByAccountStatusOrderByName(AccountStatus.ACTIVE))
                .thenReturn(List.of(activeSales(SALES_STAFF_PROFILE_ID, "Sale A")));

        var options = bookingService.listAssignableSalesStaff(Set.of("TOUR_MANAGER"));

        assertThat(options).hasSize(1);
        assertThat(options.get(0).profileId()).isEqualTo(SALES_STAFF_PROFILE_ID);
        assertThat(options.get(0).fullName()).isEqualTo("Sale A");
    }

    @Test
    void listAssignableSalesStaff_asSalesStaff_shouldThrowAccessDenied() {
        AppException ex = assertThrows(AppException.class, () ->
                bookingService.listAssignableSalesStaff(Set.of("SALES_STAFF")));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
    }

    // === decline() — ADR-ALT-ASSIGN: Sale từ chối, ghi nhận vào excluded list, auto-assign sang Sale tiếp theo ===
    @Test
    void decline_whenNoOtherSaleAvailable_shouldLeaveSalesStaffNull() {
        // Pool trống → salesStaffProfileId về null (Manager can thiệp thủ công)
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        booking.setSalesStaffProfileId(SALES_STAFF_PROFILE_ID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingTransferHistoryRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        // findAllActiveSortedByWorkload returns empty — default from setUp()

        BookingResponse response = bookingService.decline(BOOKING_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID, "Đang họp khách");

        assertThat(response.salesStaffProfileId()).isNull();
        // Sale đã từ chối phải được ghi nhận vào declinedBySalesIds
        assertThat(booking.getDeclinedBySalesIds()).contains(SALES_STAFF_PROFILE_ID);
    }

    @Test
    void decline_whenAnotherSaleIsAvailable_shouldReassignToThem() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        booking.setSalesStaffProfileId(SALES_STAFF_PROFILE_ID);
        SalesStaffProfile nextSale = activeSales(OTHER_SALES_STAFF_PROFILE_ID, "Sale B");
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingTransferHistoryRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(salesStaffProfileRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(salesStaffProfileRepository.findAllActiveSortedByWorkload(any()))
                .thenReturn(List.of(nextSale));

        BookingResponse response = bookingService.decline(BOOKING_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID, "Đang họp khách");

        assertThat(response.salesStaffProfileId()).isEqualTo(OTHER_SALES_STAFF_PROFILE_ID);
        assertThat(booking.getDeclinedBySalesIds()).contains(SALES_STAFF_PROFILE_ID);
        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.CLAIM,
                Set.of("SYSTEM"), nextSale.getAccount().getId(), "SALE_DECLINE");
    }

    @Test
    void decline_whenAlreadyInConsultation_shouldReassignWithoutClaimingAgain() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        booking.setSalesStaffProfileId(SALES_STAFF_PROFILE_ID);
        SalesStaffProfile nextSale = activeSales(OTHER_SALES_STAFF_PROFILE_ID, "Sale B");
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingTransferHistoryRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(salesStaffProfileRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(salesStaffProfileRepository.findAllActiveSortedByWorkload(any()))
                .thenReturn(List.of(nextSale));

        BookingResponse response = bookingService.decline(BOOKING_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID, "Đang họp khách");

        assertThat(response.salesStaffProfileId()).isEqualTo(OTHER_SALES_STAFF_PROFILE_ID);
        assertThat(response.status()).isEqualTo(BookingStatus.IN_CONSULTATION);
        verify(bookingStateMachine, never()).transition(any(), eq(BookingTransitionEvent.CLAIM),
                any(), any(), any());
    }

    @Test
    void decline_whenNotTheAssignedSales_shouldThrowAccessDenied() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING); // assigned to SALES_STAFF_PROFILE_ID
        booking.setSalesStaffProfileId(SALES_STAFF_PROFILE_ID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.decline(BOOKING_ID, OTHER_SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID, "Đang họp khách"));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
    }

    @Test
    void decline_whenReasonBlank_shouldThrow() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        booking.setSalesStaffProfileId(SALES_STAFF_PROFILE_ID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.decline(BOOKING_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID, "  "));

        assertThat(ex.getCode()).isEqualTo("BKG_REASON_REQUIRED");
    }

    @Test
    void reassign_whenInConsultation_shouldChangeSales() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingTransferHistoryRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(salesStaffProfileRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(salesStaffProfileRepository.findById(OTHER_SALES_STAFF_PROFILE_ID))
                .thenReturn(Optional.of(activeSales(OTHER_SALES_STAFF_PROFILE_ID, "Sale B")));

        BookingResponse response = bookingService.reassign(BOOKING_ID, OTHER_SALES_STAFF_PROFILE_ID,
                ACTOR_ACCOUNT_ID, "Bàn giao ca", Set.of("TOUR_MANAGER"));

        assertThat(response.salesStaffProfileId()).isEqualTo(OTHER_SALES_STAFF_PROFILE_ID);
        assertThat(response.salesTransferLocked()).isFalse();
    }

    @Test
    void reassign_whenContractSigned_shouldThrowSalesLocked() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(contractRepository.existsByBookingVersion_Booking_IdAndStatusIn(
                eq(BOOKING_ID), eq(List.of(ContractStatus.SIGNED, ContractStatus.TERMINATED))))
                .thenReturn(true);

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.reassign(BOOKING_ID, OTHER_SALES_STAFF_PROFILE_ID,
                        ACTOR_ACCOUNT_ID, "Bàn giao ca", Set.of("TOUR_MANAGER")));

        assertThat(ex.getCode()).isEqualTo("BKG_SALES_LOCKED");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(bookingTransferHistoryRepository, never()).save(any());
    }

    @Test
    void reassign_whenBookingConfirmed_shouldThrowSalesLocked() {
        Booking booking = bookingWithStatus(BookingStatus.CONFIRMED);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.reassign(BOOKING_ID, OTHER_SALES_STAFF_PROFILE_ID,
                        ACTOR_ACCOUNT_ID, "Bàn giao ca", Set.of("TOUR_MANAGER")));

        assertThat(ex.getCode()).isEqualTo("BKG_SALES_LOCKED");
        verify(bookingTransferHistoryRepository, never()).save(any());
    }

    @Test
    void decline_whenContractSigned_shouldThrowSalesLocked() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        booking.setSalesStaffProfileId(SALES_STAFF_PROFILE_ID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(contractRepository.existsByBookingVersion_Booking_IdAndStatusIn(
                eq(BOOKING_ID), eq(List.of(ContractStatus.SIGNED, ContractStatus.TERMINATED))))
                .thenReturn(true);

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.decline(BOOKING_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID, "Đang họp khách"));

        assertThat(ex.getCode()).isEqualTo("BKG_SALES_LOCKED");
        verify(bookingTransferHistoryRepository, never()).save(any());
    }

    @Test
    void findById_whenContractSigned_shouldFlagSalesTransferLocked() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(contractRepository.existsByBookingVersion_Booking_IdAndStatusIn(
                eq(BOOKING_ID), eq(List.of(ContractStatus.SIGNED, ContractStatus.TERMINATED))))
                .thenReturn(true);

        BookingResponse response = bookingService.findById(
                BOOKING_ID, SALES_STAFF_PROFILE_ID, Set.of("SALES_STAFF"));

        assertThat(response.salesTransferLocked()).isTrue();
    }

    @Test
    void findById_withSalesStaffOnUnassignedPendingBooking_shouldReturnBooking() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        booking.setSalesStaffProfileId(null);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        BookingResponse response = bookingService.findById(
                BOOKING_ID, OTHER_SALES_STAFF_PROFILE_ID, Set.of("SALES_STAFF"));

        assertThat(response.id()).isEqualTo(BOOKING_ID);
        assertThat(response.salesStaffProfileId()).isNull();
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
    void findById_withAssignedSalesStaff_shouldReturnBooking() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING); // assigned to SALES_STAFF_PROFILE_ID
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        BookingResponse response = bookingService.findById(BOOKING_ID, SALES_STAFF_PROFILE_ID,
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

    @Test
    void findById_withTourOperatorStaff_shouldReturnBookingForWorkspaceSummary() {
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(bookingWithStatus(BookingStatus.CONFIRMED)));

        BookingResponse response = bookingService.findById(BOOKING_ID, null, Set.of("TOUR_OPERATOR_STAFF"));

        assertThat(response.id()).isEqualTo(BOOKING_ID);
    }

    @Test
    void findById_shouldExposeLeadOperatorOnBookingResponse() {
        UUID operatorProfileId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setBookingId(BOOKING_ID);
        plan.setLeadOperatorStaffProfileId(operatorProfileId);
        plan.setStatus(OperationPlanStatus.READY);

        Account account = new Account();
        account.setFullName("Nguyen Van Operator");
        TourOperatorStaffProfile operator = new TourOperatorStaffProfile();
        operator.setId(operatorProfileId);
        operator.setAccount(account);

        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(bookingWithStatus(BookingStatus.CONFIRMED)));
        when(operationPlanRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(plan));
        when(tourOperatorStaffProfileRepository.findById(operatorProfileId)).thenReturn(Optional.of(operator));

        BookingResponse response = bookingService.findById(BOOKING_ID, TOUR_MANAGER_PROFILE_ID, Set.of("TOUR_MANAGER"));

        assertThat(response.operatorStaffProfileId()).isEqualTo(operatorProfileId);
        assertThat(response.operatorStaffName()).isEqualTo("Nguyen Van Operator");
        assertThat(response.operationPlanId()).isEqualTo(plan.getId());
        assertThat(response.operationPlanStatus()).isEqualTo("READY");
    }

    @Test
    void listAssignableOperators_asTourManager_shouldReturnActiveOperators() {
        UUID operatorProfileId = UUID.randomUUID();
        Account account = new Account();
        account.setFullName("Operator One");
        account.setEmail("op@test.vn");
        account.setStatus(AccountStatus.ACTIVE);
        TourOperatorStaffProfile operator = new TourOperatorStaffProfile();
        operator.setId(operatorProfileId);
        operator.setAccount(account);
        when(tourOperatorStaffProfileRepository.findAllByAccountStatusOrderByName(AccountStatus.ACTIVE))
                .thenReturn(List.of(operator));

        var options = bookingService.listAssignableOperators(Set.of("TOUR_MANAGER"));

        assertThat(options).hasSize(1);
        assertThat(options.get(0).profileId()).isEqualTo(operatorProfileId);
        assertThat(options.get(0).fullName()).isEqualTo("Operator One");
    }

    // === findAll() — Sales Staff sees unclaimed queue + own bookings ===
    @Test
    void findAll_withSalesStaff_shouldQueryUnclaimedQueueAndOwnBookings() {
        Booking unclaimed = bookingWithStatus(BookingStatus.PENDING);
        unclaimed.setSalesStaffProfileId(null);
        when(bookingRepository.findBySalesStaffProfileIdIsNullAndStatus(BookingStatus.PENDING))
                .thenReturn(List.of(unclaimed));
        when(bookingRepository.findBySalesStaffProfileId(SALES_STAFF_PROFILE_ID))
                .thenReturn(List.of(bookingWithStatus(BookingStatus.IN_CONSULTATION)));

        List<BookingResponse> result = bookingService.findAll(SALES_STAFF_PROFILE_ID, Set.of("SALES_STAFF"));

        assertThat(result).hasSize(2);
        org.mockito.Mockito.verify(bookingRepository)
                .findBySalesStaffProfileIdIsNullAndStatus(BookingStatus.PENDING);
        org.mockito.Mockito.verify(bookingRepository).findBySalesStaffProfileId(SALES_STAFF_PROFILE_ID);
    }

    @Test
    void findAll_withTourOperatorStaff_andNullProfileId_shouldListAllWithoutFindByIdNull() {
        when(bookingRepository.findAll()).thenReturn(List.of(bookingWithStatus(BookingStatus.CONFIRMED)));

        List<BookingResponse> result = bookingService.findAll(null, Set.of("TOUR_OPERATOR_STAFF"));

        assertThat(result).hasSize(1);
        org.mockito.Mockito.verify(bookingRepository).findAll();
        org.mockito.Mockito.verify(schoolRepresentativeProfileRepository, org.mockito.Mockito.never())
                .findById(null);
    }

    // === Seat+snapshot (2026-07-12): booking mang school_id (party), quyền theo TRƯỜNG ===
    private SchoolRepresentativeProfile profileOfSchool(UUID schoolId) {
        School school = new School();
        school.setId(schoolId);
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setSchool(school);
        return profile;
    }

    @Test
    void create_shouldSetSchoolIdResolvedFromProfile() {
        UUID schoolId = UUID.randomUUID();
        when(schoolRepresentativeProfileRepository.findById(SCHOOL_REP_PROFILE_ID))
                .thenReturn(Optional.of(profileOfSchool(schoolId)));
        org.mockito.ArgumentCaptor<Booking> captor = org.mockito.ArgumentCaptor.forClass(Booking.class);
        when(bookingRepository.save(captor.capture())).thenAnswer(i -> i.getArgument(0));

        bookingService.create(validCreateRequest(), SCHOOL_REP_PROFILE_ID, "SCHOOL_REPRESENTATIVE",
                ACTOR_ACCOUNT_ID);

        assertThat(captor.getAllValues().get(0).getSchoolId()).isEqualTo(schoolId);
    }

    @Test
    void findById_withDifferentSeatOfSameSchool_shouldReturnBooking() {
        // Trường bàn giao người đại diện: seat mới (profile khác) vẫn mở được booking cũ của trường.
        UUID schoolId = UUID.randomUUID();
        UUID newSeatProfileId = UUID.randomUUID();
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        booking.setSchoolId(schoolId);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(schoolRepresentativeProfileRepository.findById(newSeatProfileId))
                .thenReturn(Optional.of(profileOfSchool(schoolId)));

        BookingResponse response = bookingService.findById(BOOKING_ID, newSeatProfileId,
                Set.of("SCHOOL_REPRESENTATIVE"));

        assertThat(response.id()).isEqualTo(BOOKING_ID);
    }

    @Test
    void findById_withSchoolRepresentativeFromDifferentSchool_shouldThrowAccessDenied() {
        UUID bookingSchoolId = UUID.randomUUID();
        UUID otherSchoolSeatProfileId = UUID.randomUUID();
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        booking.setSchoolId(bookingSchoolId);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(schoolRepresentativeProfileRepository.findById(otherSchoolSeatProfileId))
                .thenReturn(Optional.of(profileOfSchool(UUID.randomUUID())));

        AppException ex = assertThrows(AppException.class, () -> bookingService.findById(
                BOOKING_ID,
                otherSchoolSeatProfileId,
                Set.of("SCHOOL_REPRESENTATIVE")));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    // === create() — kênh OFFLINE (ADR-ALT-01): sale tạo hộ, tự sở hữu, không round-robin ===
    @Test
    void create_offlineBySales_shouldOwnDirectlyWithoutRoundRobin() {
        CreateBookingRequest req = validCreateRequest();
        req.setChannel(BookingChannel.OFFLINE);
        req.setSchoolRepresentativeProfileId(SCHOOL_REP_PROFILE_ID);
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        BookingResponse response = bookingService.create(req, SALES_STAFF_PROFILE_ID, "SALES_STAFF",
                ACTOR_ACCOUNT_ID);

        assertThat(response.channel()).isEqualTo(BookingChannel.OFFLINE);
        assertThat(response.salesStaffProfileId()).isEqualTo(SALES_STAFF_PROFILE_ID);
        org.mockito.Mockito.verify(salesStaffProfileRepository, org.mockito.Mockito.never())
                .findAllByOrderByCreatedAtAscIdAsc();
    }

    @Test
    void create_offlineWithoutContactProfile_shouldThrowContactRequired() {
        CreateBookingRequest req = validCreateRequest();
        req.setChannel(BookingChannel.OFFLINE);
        req.setSchoolRepresentativeProfileId(null);

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.create(req, SALES_STAFF_PROFILE_ID, "SALES_STAFF", ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTACT_REQUIRED");
    }

    @Test
    void create_offlineBySchoolRep_shouldThrowAccessDenied() {
        CreateBookingRequest req = validCreateRequest();
        req.setChannel(BookingChannel.OFFLINE);
        req.setSchoolRepresentativeProfileId(SCHOOL_REP_PROFILE_ID);

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.create(req, SCHOOL_REP_PROFILE_ID, "SCHOOL_REPRESENTATIVE", ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
    }

    // === recordRejection() — sale ghi nhận hộ trường từ chối (kênh OFFLINE, ADR-ALT-02) ===
    private Booking offlineProposalSentBooking() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        booking.setChannel(BookingChannel.OFFLINE);
        return booking;
    }

    @Test
    void recordRejection_valid_shouldVoidVersionAndTransitionBack() {
        Booking booking = offlineProposalSentBooking();
        BookingVersion version = new BookingVersion();
        version.setId(UUID.randomUUID());
        version.setStatus(BookingVersionStatus.SENT);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingVersionRepository.findByBooking_IdAndStatus(BOOKING_ID, BookingVersionStatus.SENT))
                .thenReturn(Optional.of(version));
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        bookingService.recordRejection(BOOKING_ID, "Giá vượt ngân sách", SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(version.getStatus()).isEqualTo(BookingVersionStatus.VOID);
        assertThat(version.getDecisionSource()).isEqualTo(ProposalDecisionSource.SALES_RECORDED);
        assertThat(version.getDecisionNote()).isEqualTo("Giá vượt ngân sách");
        org.mockito.Mockito.verify(bookingStateMachine).transition(booking,
                BookingTransitionEvent.PROPOSAL_REJECTED, Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID,
                "Giá vượt ngân sách");
    }

    @Test
    void recordRejection_onOnlineBooking_shouldThrowChannelInvalid() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT); // ONLINE mặc định
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.recordRejection(BOOKING_ID, "Lý do", SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CHANNEL_INVALID");
    }

    @Test
    void recordRejection_withoutReason_shouldThrow() {
        AppException ex = assertThrows(AppException.class, () ->
                bookingService.recordRejection(BOOKING_ID, "  ", SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_REASON_REQUIRED");
    }

    @Test
    void recordRejection_byOtherSales_shouldThrowAccessDenied() {
        Booking booking = offlineProposalSentBooking(); // sở hữu bởi SALES_STAFF_PROFILE_ID
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.recordRejection(BOOKING_ID, "Lý do", OTHER_SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
    }

    // === cancel() — ADR-ALT-01: school rep không hủy booking OFFLINE ===
    @Test
    void cancel_offlineBySchoolRep_shouldThrowChannelInvalid() {
        Booking booking = offlineProposalSentBooking();
        booking.setStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class, () ->
                bookingService.cancel(BOOKING_ID, "Không cần nữa", Set.of("SCHOOL_REPRESENTATIVE"), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CHANNEL_INVALID");
        org.mockito.Mockito.verify(bookingStateMachine, org.mockito.Mockito.never())
                .transition(any(), any(), any(), any(), any());
    }

    @Test
    void cancel_offlineBySales_shouldTransition() {
        Booking booking = offlineProposalSentBooking();
        booking.setStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        bookingService.cancel(BOOKING_ID, "Trường đổi ý", Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID);

        org.mockito.Mockito.verify(bookingStateMachine).transition(booking,
                BookingTransitionEvent.CANCEL, Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID, "Trường đổi ý");
    }

    // === create() — round-robin Sales Staff assignment for school-rep-created bookings ===
    @Test
    void cancel_bySalesViaApi_withoutSchoolRequestDetails_shouldThrow() {
        Booking booking = offlineProposalSentBooking();
        booking.setStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class, () -> bookingService.cancel(
                BOOKING_ID, "School cancelled", null, "PHONE", Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CANCELLATION_REQUEST_REQUIRED");
    }

    @Test
    void cancel_bySalesViaApi_shouldWriteStructuredSchoolRequestAudit() {
        Booking booking = offlineProposalSentBooking();
        booking.setStatus(BookingStatus.IN_CONSULTATION);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        bookingService.cancel(BOOKING_ID, "School cancelled", "School representative", "PHONE",
                Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID);

        org.mockito.Mockito.verify(bookingStateMachine).transition(booking,
                BookingTransitionEvent.CANCEL, Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID, "School cancelled",
                Map.of("cancelledOnBehalfOfSchool", true, "requestedBy", "School representative",
                        "requestChannel", "PHONE"));
    }

    @Test
    void create_withSchoolRepresentativeRole_andNoSalesAvailable_shouldLeaveUnclaimedForManagerIntervention() {
        // ADR-ALT-ASSIGN: Pool trống → salesStaffProfileId = null sau auto-assign
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingTransferHistoryRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        // findAllActiveSortedByWorkload returns empty — default from setUp()

        BookingResponse response = bookingService.create(validCreateRequest(), SCHOOL_REP_PROFILE_ID,
                "SCHOOL_REPRESENTATIVE", ACTOR_ACCOUNT_ID);

        assertThat(response.salesStaffProfileId()).isNull();
    }

    @Test
    void create_withSchoolRepresentativeRole_andSalesAvailable_shouldAutoAssignToLeastBusy() {
        // ADR-ALT-ASSIGN: Pool không trống → gán Sale ít việc nhất và CLAIM → IN_CONSULTATION
        SalesStaffProfile targetSale = activeSales(SALES_STAFF_PROFILE_ID, "Sale A");
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingTransferHistoryRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(salesStaffProfileRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(salesStaffProfileRepository.findAllActiveSortedByWorkload(any()))
                .thenReturn(List.of(targetSale));
        doAnswer(invocation -> {
            Booking booking = invocation.getArgument(0);
            BookingTransitionEvent event = invocation.getArgument(1);
            if (event == BookingTransitionEvent.SUBMIT) {
                booking.setStatus(BookingStatus.PENDING);
            } else if (event == BookingTransitionEvent.CLAIM) {
                booking.setStatus(BookingStatus.IN_CONSULTATION);
            }
            return null;
        }).when(bookingStateMachine).transition(any(), any(), any(), any(), any());

        BookingResponse response = bookingService.create(validCreateRequest(), SCHOOL_REP_PROFILE_ID,
                "SCHOOL_REPRESENTATIVE", ACTOR_ACCOUNT_ID);

        assertThat(response.salesStaffProfileId()).isEqualTo(SALES_STAFF_PROFILE_ID);
        assertThat(response.status()).isEqualTo(BookingStatus.IN_CONSULTATION);
        verify(bookingStateMachine).transition(any(), eq(BookingTransitionEvent.CLAIM),
                eq(Set.of("SYSTEM")), eq(targetSale.getAccount().getId()), eq("AUTO_ASSIGN"));
    }
}
