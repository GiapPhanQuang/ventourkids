package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Covers the full transition matrix defined by ADR-03 §4 (KTBMS-BOOKING-TDD-001 BKG-TC-001~012).
 */
@ExtendWith(MockitoExtension.class)
class BookingStateMachineImplTest {

    private static final UUID ACTOR_ID = UUID.randomUUID();

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private BookingStateMachine stateMachine;

    @BeforeEach
    void setUp() {
        stateMachine = new BookingStateMachineImpl(auditLogRepository, eventPublisher);
    }

    private Booking bookingWithStatus(BookingStatus status) {
        Booking booking = new Booking();
        booking.setId(UUID.randomUUID());
        booking.setStatus(status);
        return booking;
    }

    // === BKG-TC-001 ===
    @Test
    void transition_draftToPending_withSchoolRepOrSalesStaff_shouldSucceedAndWriteHistory() {
        Booking booking = bookingWithStatus(BookingStatus.DRAFT);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.SUBMIT,
                Set.of("SCHOOL_REPRESENTATIVE"), ACTOR_ID, null);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING);
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getFromStatus()).isEqualTo(BookingStatus.DRAFT.name());
        assertThat(captor.getValue().getToStatus()).isEqualTo(BookingStatus.PENDING.name());
        assertThat(captor.getValue().getActorAccountId()).isEqualTo(ACTOR_ID);
    }

    @Test
    void transition_draftToPending_withSalesStaff_shouldSucceed() {
        Booking booking = bookingWithStatus(BookingStatus.DRAFT);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.SUBMIT, Set.of("SALES_STAFF"), ACTOR_ID, null);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING);
    }

    // === BKG-TC-002 ===
    @Test
    void transition_pendingDirectlyToConfirmed_shouldThrowInvalidTransition() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);

        AppException ex = assertThrows(AppException.class, () ->
                stateMachine.transition(booking, BookingTransitionEvent.TOUR_CONFIRMED,
                        Set.of("TOUR_MANAGER"), ACTOR_ID, null));

        assertThat(ex.getCode()).isEqualTo("BKG_INVALID_STATUS_TRANSITION");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING);
        verify(auditLogRepository, never()).save(any());
    }

    // === BKG-TC-003 — contract approve is not a booking transition (lives on Contract entity) ===
    @Test
    void transition_contractApprovedEvent_fromAccepted_shouldThrowInvalidTransition() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);

        AppException ex = assertThrows(AppException.class, () ->
                stateMachine.transition(booking, BookingTransitionEvent.TOUR_CONFIRMED,
                        Set.of("TOUR_MANAGER"), ACTOR_ID, null));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.ACCEPTED);
        verify(auditLogRepository, never()).save(any());
    }

    // === BKG-TC-004 — reject proposal is a valid "backward" transition, not an error ===
    @Test
    void transition_proposalSentToInConsultation_onReject_shouldSucceed() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.PROPOSAL_REJECTED,
                Set.of("SCHOOL_REPRESENTATIVE"), ACTOR_ID, "Giá cao quá");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.IN_CONSULTATION);
    }

    @Test
    void transition_proposalSentToInConsultation_onExpire_withSystemRole_shouldSucceed() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.PROPOSAL_EXPIRED,
                Set.of("SYSTEM"), ACTOR_ID, "Proposal expired");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.IN_CONSULTATION);
    }

    // === BKG-TC-006~012 — remaining forward transitions ===
    @Test
    void transition_pendingToInConsultation_withSalesStaff_shouldSucceed() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.CLAIM, Set.of("SALES_STAFF"), ACTOR_ID, null);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.IN_CONSULTATION);
    }

    @Test
    void transition_pendingToInConsultation_withTourManager_shouldSucceed() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.CLAIM, Set.of("TOUR_MANAGER"), ACTOR_ID, null);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.IN_CONSULTATION);
    }

    @Test
    void transition_pendingToInConsultation_withSystem_shouldSucceed() {
        Booking booking = bookingWithStatus(BookingStatus.PENDING);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.CLAIM, Set.of("SYSTEM"), ACTOR_ID, "AUTO_ASSIGN");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.IN_CONSULTATION);
    }

    @Test
    void transition_inConsultationToProposalSent_withSalesStaff_shouldSucceed() {
        Booking booking = bookingWithStatus(BookingStatus.IN_CONSULTATION);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.PROPOSAL_CREATED, Set.of("SALES_STAFF"), ACTOR_ID, null);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PROPOSAL_SENT);
    }

    @Test
    void transition_proposalSentToAccepted_withSchoolRep_shouldSucceed() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.PROPOSAL_ACCEPTED,
                Set.of("SCHOOL_REPRESENTATIVE"), ACTOR_ID, null);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.ACCEPTED);
    }

    @Test
    void transition_acceptedToConfirmed_withSalesStaff_shouldSucceed() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.TOUR_CONFIRMED, Set.of("SALES_STAFF"), ACTOR_ID, null);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"DRAFT", "PENDING", "IN_CONSULTATION"})
    void transition_toCancelled_fromEarlyStatuses_withAnyOfTheThreeRoles_shouldSucceed(BookingStatus from) {
        Booking booking = bookingWithStatus(from);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.CANCEL,
                Set.of("SCHOOL_REPRESENTATIVE"), ACTOR_ID, "Không cần nữa");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void transition_toCancelled_fromConfirmed_withCancelEvent_shouldThrowInvalidTransition() {
        Booking booking = bookingWithStatus(BookingStatus.CONFIRMED);

        AppException ex = assertThrows(AppException.class, () ->
                stateMachine.transition(booking, BookingTransitionEvent.CANCEL,
                        Set.of("TOUR_MANAGER"), ACTOR_ID, null));

        assertThat(ex.getCode()).isEqualTo("BKG_INVALID_STATUS_TRANSITION");
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"ACCEPTED", "CONFIRMED"})
    void transition_tourCancelled_fromAcceptedOrConfirmed_withTourManager_shouldSucceed(BookingStatus from) {
        Booking booking = bookingWithStatus(from);
        when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        stateMachine.transition(booking, BookingTransitionEvent.TOUR_CANCELLED,
                Set.of("TOUR_MANAGER"), ACTOR_ID, "Trường hủy sát ngày");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void transition_tourCancelled_withSalesStaff_shouldThrowAccessDenied() {
        Booking booking = bookingWithStatus(BookingStatus.CONFIRMED);

        AppException ex = assertThrows(AppException.class, () ->
                stateMachine.transition(booking, BookingTransitionEvent.TOUR_CANCELLED,
                        Set.of("SALES_STAFF"), ACTOR_ID, null));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
    }
}
