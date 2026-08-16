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
import com.ventourkids.management.operationplan.entity.InsuranceStatus;
import com.ventourkids.management.operationplan.event.OperationPlanEvents;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Implements the transition table from EDS-002 §3 (businessflow §3.4). See
 * {@link OperationPlanStateMachine} for why actor authorization lives in the service layer, not here.
 */
@Service
public class OperationPlanStateMachineImpl implements OperationPlanStateMachine {

    private record TransitionRule(OperationPlanStatus from, OperationPlanTransitionEvent event,
            OperationPlanStatus to) {
    }

    private static final List<TransitionRule> RULES = List.of(
            new TransitionRule(OperationPlanStatus.PENDING_PLANNING, OperationPlanTransitionEvent.CLAIM,
                    OperationPlanStatus.PLANNING),
            new TransitionRule(OperationPlanStatus.PLANNING, OperationPlanTransitionEvent.SUBMIT,
                    OperationPlanStatus.IN_REVIEW),
            new TransitionRule(OperationPlanStatus.IN_REVIEW, OperationPlanTransitionEvent.RETURN,
                    OperationPlanStatus.PLANNING),
            new TransitionRule(OperationPlanStatus.IN_REVIEW, OperationPlanTransitionEvent.APPROVE,
                    OperationPlanStatus.APPROVED),
            new TransitionRule(OperationPlanStatus.APPROVED, OperationPlanTransitionEvent.LOCK,
                    OperationPlanStatus.READY),
            new TransitionRule(OperationPlanStatus.READY, OperationPlanTransitionEvent.START,
                    OperationPlanStatus.IN_PROGRESS),
            new TransitionRule(OperationPlanStatus.IN_PROGRESS, OperationPlanTransitionEvent.COMPLETE,
                    OperationPlanStatus.COMPLETED),
            new TransitionRule(OperationPlanStatus.PENDING_PLANNING, OperationPlanTransitionEvent.CANCEL,
                    OperationPlanStatus.CANCELLED),
            new TransitionRule(OperationPlanStatus.PLANNING, OperationPlanTransitionEvent.CANCEL,
                    OperationPlanStatus.CANCELLED),
            new TransitionRule(OperationPlanStatus.IN_REVIEW, OperationPlanTransitionEvent.CANCEL,
                    OperationPlanStatus.CANCELLED),
            new TransitionRule(OperationPlanStatus.APPROVED, OperationPlanTransitionEvent.CANCEL,
                    OperationPlanStatus.CANCELLED),
            // TM-only theo nghiệp vụ (kèm xử lý hợp đồng/refund) — chỉ role, không phải state
            // machine, chặn; xem OperationPlanServiceImpl.cancel() authorization.
            new TransitionRule(OperationPlanStatus.READY, OperationPlanTransitionEvent.CANCEL,
                    OperationPlanStatus.CANCELLED));

    private static final Set<OperationPlanTransitionEvent> SYNCS_BOOKING_ONGOING =
            Set.of(OperationPlanTransitionEvent.START);
    private static final Set<OperationPlanTransitionEvent> SYNCS_BOOKING_COMPLETED =
            Set.of(OperationPlanTransitionEvent.COMPLETE);
    private static final Set<OperationPlanStatus> EXPIRES_FIELD_GRANTS = EnumSet.of(
            OperationPlanStatus.COMPLETED, OperationPlanStatus.CANCELLED);

    private final AuditLogRepository auditLogRepository;
    private final BookingRepository bookingRepository;
    private final BookingStateMachine bookingStateMachine;
    private final TripFieldGrantService tripFieldGrantService;
    private final OperationVehicleService operationVehicleService;
    private final ApplicationEventPublisher eventPublisher;

    public OperationPlanStateMachineImpl(AuditLogRepository auditLogRepository,
            BookingRepository bookingRepository, BookingStateMachine bookingStateMachine,
            TripFieldGrantService tripFieldGrantService,
            OperationVehicleService operationVehicleService,
            ApplicationEventPublisher eventPublisher) {
        this.auditLogRepository = auditLogRepository;
        this.bookingRepository = bookingRepository;
        this.bookingStateMachine = bookingStateMachine;
        this.tripFieldGrantService = tripFieldGrantService;
        this.operationVehicleService = operationVehicleService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public void transition(OperationPlan plan, OperationPlanTransitionEvent event, UUID actorAccountId,
            String reason) {
        TransitionRule rule = RULES.stream()
                .filter(r -> r.from() == plan.getStatus() && r.event() == event)
                .findFirst()
                .orElseThrow(() -> new AppException("OPPLAN_INVALID_STATUS_TRANSITION",
                        "Invalid operation plan status transition", HttpStatus.CONFLICT));

        OperationPlanStatus fromStatus = plan.getStatus();
        plan.setStatus(rule.to());

        // Manager approval of the operation plan is also the approval of its submitted
        // insurance documents. Preserve documents that were already verified so their
        // original verifier/audit timestamp remains intact.
        if (event == OperationPlanTransitionEvent.APPROVE) {
            approvePendingInsuranceDocuments(plan, actorAccountId);
        }

        AuditLog log = AuditLog.of("OPERATION_PLAN", "STATUS_CHANGE", actorAccountId, plan.getId(), "OPERATION_PLAN");
        log.setFromStatus(fromStatus.name());
        log.setToStatus(rule.to().name());
        log.setReason(reason);
        auditLogRepository.save(log);

        // ADR-OPPLAN-state-machine-and-seed §D1 — IN_PROGRESS/COMPLETED đồng bộ ngược Booking.
        if (SYNCS_BOOKING_ONGOING.contains(event)) {
            syncBooking(plan, BookingTransitionEvent.TOUR_STARTED, actorAccountId);
            eventPublisher.publishEvent(new OperationPlanEvents.Started(plan.getId(), actorAccountId, Instant.now()));
        } else if (SYNCS_BOOKING_COMPLETED.contains(event)) {
            syncBooking(plan, BookingTransitionEvent.TOUR_COMPLETED, actorAccountId);
            eventPublisher.publishEvent(new OperationPlanEvents.Completed(plan.getId(), actorAccountId, Instant.now()));
        }

        if (EXPIRES_FIELD_GRANTS.contains(rule.to())) {
            tripFieldGrantService.expireAllForPlan(plan.getId());
        }

        // GPS vehicle assignments become active at READY.  A cancelled READY
        // plan must release them just like a completed plan, while retaining
        // the reservation stored on operation_vehicles for audit history.
        if (rule.to() == OperationPlanStatus.CANCELLED) {
            operationVehicleService.deactivatePlanTrackers(plan.getId());
        }
    }

    @Override
    public void recordLeadReassignment(OperationPlan plan, UUID actorAccountId, String reason) {
        AuditLog log = AuditLog.of("OPERATION_PLAN", "STATUS_CHANGE", actorAccountId, plan.getId(), "OPERATION_PLAN");
        log.setFromStatus(plan.getStatus().name());
        log.setToStatus(plan.getStatus().name());
        log.setReason(reason);
        auditLogRepository.save(log);
    }

    @Override
    public void recordRosterLock(OperationPlan plan, UUID actorAccountId, String reason) {
        AuditLog log = AuditLog.of("OPERATION_PLAN", "ROSTER_LOCKED", actorAccountId, plan.getId(), "OPERATION_PLAN");
        log.setFromStatus(plan.getStatus().name());
        log.setToStatus(plan.getStatus().name());
        log.setReason(reason);
        auditLogRepository.save(log);
    }

    private void approvePendingInsuranceDocuments(OperationPlan plan, UUID actorAccountId) {
        Instant approvedAt = Instant.now();
        plan.getInsuranceDocuments().stream()
                .filter(document -> document.getStatus() == InsuranceStatus.PENDING)
                .forEach(document -> {
                    document.setStatus(InsuranceStatus.VERIFIED);
                    document.setVerifiedAt(approvedAt);
                    document.setVerifiedByAccountId(actorAccountId);
                });
    }

    private void syncBooking(OperationPlan plan, BookingTransitionEvent event, UUID actorAccountId) {
        Booking booking = bookingRepository.findById(plan.getBookingId())
                .orElseThrow(() -> new AppException("BKG_BOOKING_NOT_FOUND",
                        "Booking not found for operation plan", HttpStatus.NOT_FOUND));

        // Idempotent + heal skipped START sync: plan can be IN_PROGRESS while booking stayed CONFIRMED
        // (auto-complete then failed on TOUR_COMPLETED because only ONGOING → COMPLETED is allowed).
        if (event == BookingTransitionEvent.TOUR_STARTED) {
            if (booking.getStatus() == BookingStatus.ONGOING
                    || booking.getStatus() == BookingStatus.COMPLETED) {
                return;
            }
        } else if (event == BookingTransitionEvent.TOUR_COMPLETED) {
            if (booking.getStatus() == BookingStatus.COMPLETED) {
                return;
            }
            if (booking.getStatus() == BookingStatus.CONFIRMED) {
                bookingStateMachine.transition(
                        booking,
                        BookingTransitionEvent.TOUR_STARTED,
                        Set.of("SYSTEM"),
                        actorAccountId,
                        "HEAL_BOOKING_BEFORE_TOUR_COMPLETED");
                bookingRepository.save(booking);
            }
        }

        bookingStateMachine.transition(booking, event, Set.of("SYSTEM"), actorAccountId, null);
        bookingRepository.save(booking);
    }
}
