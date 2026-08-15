package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.service.BookingStateMachine;
import com.ventourkids.features.booking.service.BookingTransitionEvent;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.parent.service.TripFieldGrantService;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.InsuranceDocument;
import com.ventourkids.management.operationplan.entity.InsuranceStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests per KTBMS-OPPLAN-TDD-002 §Nhóm B — TC-111/112/114 (state machine + BR-118 + Booking sync). */
@ExtendWith(MockitoExtension.class)
class OperationPlanStateMachineImplTest {

    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private BookingStateMachine bookingStateMachine;
    @Mock
    private TripFieldGrantService tripFieldGrantService;
    @Mock
    private OperationVehicleService operationVehicleService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private OperationPlanStateMachine stateMachine;

    @BeforeEach
    void setUp() {
        stateMachine = new OperationPlanStateMachineImpl(
                auditLogRepository, bookingRepository, bookingStateMachine, tripFieldGrantService,
                operationVehicleService, eventPublisher);
    }

    private OperationPlan makePlan(OperationPlanStatus status) {
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setBookingId(UUID.randomUUID());
        plan.setStatus(status);
        return plan;
    }

    // OPPLAN-TC-111 — mọi transition hợp lệ trong chuỗi chính đều ghi 1 dòng history.
    @ParameterizedTest
    @CsvSource({
            "PENDING_PLANNING, CLAIM,   PLANNING",
            "PLANNING,         SUBMIT,  IN_REVIEW",
            "IN_REVIEW,        APPROVE, APPROVED",
            "APPROVED,         LOCK,    READY",
    })
    void transition_validRule_mutatesStatusAndWritesHistory(OperationPlanStatus from, String eventName,
            OperationPlanStatus to) {
        OperationPlan plan = makePlan(from);
        UUID actorAccountId = UUID.randomUUID();

        stateMachine.transition(plan, OperationPlanTransitionEvent.valueOf(eventName), actorAccountId, "lý do");

        assertThat(plan.getStatus()).isEqualTo(to);
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getFromStatus()).isEqualTo(from.name());
        assertThat(captor.getValue().getToStatus()).isEqualTo(to.name());
        assertThat(captor.getValue().getActorAccountId()).isEqualTo(actorAccountId);
    }

    @Test
    void transition_approve_verifiesPendingInsuranceDocumentsWithManagerAsVerifier() {
        OperationPlan plan = makePlan(OperationPlanStatus.IN_REVIEW);
        InsuranceDocument pending = new InsuranceDocument();
        pending.setStatus(InsuranceStatus.PENDING);
        InsuranceDocument verified = new InsuranceDocument();
        verified.setStatus(InsuranceStatus.VERIFIED);
        UUID originalVerifier = UUID.randomUUID();
        verified.setVerifiedByAccountId(originalVerifier);
        plan.setInsuranceDocuments(List.of(pending, verified));
        UUID managerAccountId = UUID.randomUUID();

        stateMachine.transition(plan, OperationPlanTransitionEvent.APPROVE, managerAccountId, null);

        assertThat(plan.getStatus()).isEqualTo(OperationPlanStatus.APPROVED);
        assertThat(pending.getStatus()).isEqualTo(InsuranceStatus.VERIFIED);
        assertThat(pending.getVerifiedByAccountId()).isEqualTo(managerAccountId);
        assertThat(pending.getVerifiedAt()).isNotNull();
        assertThat(verified.getVerifiedByAccountId()).isEqualTo(originalVerifier);
    }

    // OPPLAN-TC-112 — transition ngoài bảng (vd PENDING_PLANNING→READY) → 409, không ghi history.
    @Test
    void transition_invalidRule_throwsAndDoesNotWriteHistory() {
        OperationPlan plan = makePlan(OperationPlanStatus.PENDING_PLANNING);

        assertThatThrownBy(() -> stateMachine.transition(plan, OperationPlanTransitionEvent.LOCK,
                UUID.randomUUID(), null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_INVALID_STATUS_TRANSITION");

        assertThat(plan.getStatus()).isEqualTo(OperationPlanStatus.PENDING_PLANNING);
        verify(auditLogRepository, never()).save(any());
    }

    // OPPLAN-TC-114 — IN_PROGRESS/COMPLETED đồng bộ Booking → ONGOING/COMPLETED.
    @Test
    void transition_start_syncsBookingToOngoing() {
        OperationPlan plan = makePlan(OperationPlanStatus.READY);
        Booking booking = new Booking();
        booking.setId(plan.getBookingId());
        booking.setStatus(BookingStatus.CONFIRMED);
        when(bookingRepository.findById(plan.getBookingId())).thenReturn(Optional.of(booking));
        UUID actorAccountId = UUID.randomUUID();

        stateMachine.transition(plan, OperationPlanTransitionEvent.START, actorAccountId, null);

        assertThat(plan.getStatus()).isEqualTo(OperationPlanStatus.IN_PROGRESS);
        verify(bookingStateMachine).transition(eq(booking), eq(BookingTransitionEvent.TOUR_STARTED),
                eq(Set.of("SYSTEM")), eq(actorAccountId), any());
        verify(bookingRepository).save(booking);
    }

    @Test
    void transition_complete_syncsBookingToCompleted() {
        OperationPlan plan = makePlan(OperationPlanStatus.IN_PROGRESS);
        Booking booking = new Booking();
        booking.setId(plan.getBookingId());
        booking.setStatus(BookingStatus.ONGOING);
        when(bookingRepository.findById(plan.getBookingId())).thenReturn(Optional.of(booking));
        UUID actorAccountId = UUID.randomUUID();

        stateMachine.transition(plan, OperationPlanTransitionEvent.COMPLETE, actorAccountId, null);

        assertThat(plan.getStatus()).isEqualTo(OperationPlanStatus.COMPLETED);
        verify(bookingStateMachine).transition(eq(booking), eq(BookingTransitionEvent.TOUR_COMPLETED),
                eq(Set.of("SYSTEM")), eq(actorAccountId), any());
        verify(bookingStateMachine, never()).transition(eq(booking), eq(BookingTransitionEvent.TOUR_STARTED),
                any(), any(), any());
    }

    @Test
    void transition_complete_healsConfirmedBookingThenCompletes() {
        OperationPlan plan = makePlan(OperationPlanStatus.IN_PROGRESS);
        Booking booking = new Booking();
        booking.setId(plan.getBookingId());
        booking.setStatus(BookingStatus.CONFIRMED);
        when(bookingRepository.findById(plan.getBookingId())).thenReturn(Optional.of(booking));
        UUID actorAccountId = UUID.randomUUID();

        org.mockito.Mockito.doAnswer(invocation -> {
            booking.setStatus(BookingStatus.ONGOING);
            return null;
        }).when(bookingStateMachine).transition(
                eq(booking), eq(BookingTransitionEvent.TOUR_STARTED), any(), any(), any());

        stateMachine.transition(plan, OperationPlanTransitionEvent.COMPLETE, actorAccountId, null);

        assertThat(plan.getStatus()).isEqualTo(OperationPlanStatus.COMPLETED);
        verify(bookingStateMachine).transition(eq(booking), eq(BookingTransitionEvent.TOUR_STARTED),
                eq(Set.of("SYSTEM")), eq(actorAccountId), eq("HEAL_BOOKING_BEFORE_TOUR_COMPLETED"));
        verify(bookingStateMachine).transition(eq(booking), eq(BookingTransitionEvent.TOUR_COMPLETED),
                eq(Set.of("SYSTEM")), eq(actorAccountId), any());
    }

    @Test
    void transition_planningToInReview_doesNotTouchBooking() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);

        stateMachine.transition(plan, OperationPlanTransitionEvent.SUBMIT, UUID.randomUUID(), null);

        verify(bookingRepository, never()).findById(any());
        verify(bookingStateMachine, never()).transition(any(), any(), any(), any(), any());
    }

    @Test
    void transition_cancelReadyPlan_releasesActiveTrackerAssignments() {
        OperationPlan plan = makePlan(OperationPlanStatus.READY);

        stateMachine.transition(plan, OperationPlanTransitionEvent.CANCEL, UUID.randomUUID(), "Huỷ kế hoạch");

        assertThat(plan.getStatus()).isEqualTo(OperationPlanStatus.CANCELLED);
        verify(operationVehicleService).deactivatePlanTrackers(plan.getId());
    }

    @Test
    void recordLeadReassignment_writesHistoryWithSameFromAndToStatus() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        UUID tmAccountId = UUID.randomUUID();

        stateMachine.recordLeadReassignment(plan, tmAccountId, "đổi lead");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getFromStatus()).isEqualTo("PLANNING");
        assertThat(captor.getValue().getToStatus()).isEqualTo("PLANNING");
        assertThat(captor.getValue().getReason()).isEqualTo("đổi lead");
        assertThat(plan.getStatus()).isEqualTo(OperationPlanStatus.PLANNING);
    }
}
