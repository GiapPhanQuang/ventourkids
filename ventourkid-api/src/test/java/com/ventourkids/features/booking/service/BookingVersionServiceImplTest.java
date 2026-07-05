package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.BookingVersionResponse;
import com.ventourkids.features.booking.dto.CreateProposalRequest;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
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
    private static final UUID ACTOR_ACCOUNT_ID = UUID.randomUUID();

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private BookingVersionRepository bookingVersionRepository;
    @Mock
    private BookingStateMachine bookingStateMachine;

    private BookingVersionService bookingVersionService;

    @BeforeEach
    void setUp() {
        bookingVersionService = new BookingVersionServiceImpl(bookingRepository, bookingVersionRepository,
                bookingStateMachine);
    }

    private Booking bookingWithStatus(BookingStatus status) {
        Booking booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setStatus(status);
        return booking;
    }

    private CreateProposalRequest validRequest() {
        CreateProposalRequest req = new CreateProposalRequest();
        req.setNumberOfStudents(80);
        req.setPricePerStudent(new BigDecimal("850000"));
        req.setDepositAmount(new BigDecimal("20400000"));
        req.setPaymentDueDate(LocalDate.now().plusDays(30));
        req.setProposalValidUntil(LocalDate.now().plusDays(15));
        req.setPaymentTerms("30% đặt cọc, 70% trước ngày khởi hành 7 ngày");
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

    // === accept() — BR-112 ===
    @Test
    void accept_whenAlreadyAccepted_shouldThrowNotMutable() {
        BookingVersion version = new BookingVersion();
        version.setId(VERSION_ID);
        version.setStatus(BookingVersionStatus.ACCEPTED);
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

    // === expireOverdueProposals() — BVA boundary ===
    @Test
    void expireOverdueProposals_whenValidUntilYesterday_shouldVoidAndRevertBookingStatus() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        BookingVersion expired = new BookingVersion();
        expired.setId(VERSION_ID);
        expired.setStatus(BookingVersionStatus.SENT);
        expired.setBooking(booking);
        expired.setProposalValidUntil(LocalDate.now().minusDays(1));
        when(bookingVersionRepository.findByStatusAndProposalValidUntilBefore(
                BookingVersionStatus.SENT, LocalDate.now())).thenReturn(List.of(expired));
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        bookingVersionService.expireOverdueProposals();

        assertThat(expired.getStatus()).isEqualTo(BookingVersionStatus.VOID);
        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.PROPOSAL_EXPIRED,
                java.util.Set.of("SYSTEM"), BookingVersionServiceImpl.SYSTEM_ACTOR_ID,
                "Proposal expired — past proposalValidUntil");
    }
}
