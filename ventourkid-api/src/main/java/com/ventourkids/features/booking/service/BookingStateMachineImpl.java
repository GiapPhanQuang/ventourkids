package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.event.BookingStatusChangedEvent;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Implements the transition table from ADR-03 §4. This is the ONLY place in the
 * codebase allowed to change {@code Booking.status} — every service that needs
 * a status change must call {@link #transition}.
 */
@Service
public class BookingStateMachineImpl implements BookingStateMachine {

    /** A single allowed (fromStatus, event) -> toStatus row, gated by actor role. */
    private record TransitionRule(BookingStatus from, BookingTransitionEvent event, BookingStatus to,
            Set<String> allowedRoles) {
    }

    private static final List<TransitionRule> RULES = List.of(
            new TransitionRule(BookingStatus.DRAFT, BookingTransitionEvent.SUBMIT, BookingStatus.PENDING,
                    Set.of("SCHOOL_REPRESENTATIVE", "SALES_STAFF")),
            new TransitionRule(BookingStatus.PENDING, BookingTransitionEvent.CLAIM, BookingStatus.IN_CONSULTATION,
                    Set.of("SALES_STAFF", "TOUR_MANAGER", "ADMIN", "SYSTEM")),
            new TransitionRule(BookingStatus.IN_CONSULTATION, BookingTransitionEvent.PROPOSAL_CREATED,
                    BookingStatus.PROPOSAL_SENT, Set.of("SALES_STAFF")),
            new TransitionRule(BookingStatus.PROPOSAL_SENT, BookingTransitionEvent.PROPOSAL_ACCEPTED,
                    BookingStatus.ACCEPTED, Set.of("SCHOOL_REPRESENTATIVE", "SALES_STAFF")),
            new TransitionRule(BookingStatus.PROPOSAL_SENT, BookingTransitionEvent.PROPOSAL_REJECTED,
                    BookingStatus.IN_CONSULTATION, Set.of("SCHOOL_REPRESENTATIVE", "SALES_STAFF")),
            new TransitionRule(BookingStatus.PROPOSAL_SENT, BookingTransitionEvent.PROPOSAL_EXPIRED,
                    BookingStatus.IN_CONSULTATION, Set.of("SYSTEM")),
            // Contract lifecycle is on contracts.status; booking confirms directly after signed finalize.
            new TransitionRule(BookingStatus.ACCEPTED, BookingTransitionEvent.TOUR_CONFIRMED,
                    BookingStatus.CONFIRMED, Set.of("SALES_STAFF")),
            // Đồng bộ ngược từ OperationPlan (ADR-OPPLAN-state-machine-and-seed §D1) — actor là
            // SYSTEM vì đây là cascade tự động khi operator/TM đổi trạng thái operation plan, không
            // phải thao tác trực tiếp của người dùng lên booking (cùng mẫu PROPOSAL_EXPIRED).
            new TransitionRule(BookingStatus.CONFIRMED, BookingTransitionEvent.TOUR_STARTED,
                    BookingStatus.ONGOING, Set.of("SYSTEM")),
            new TransitionRule(BookingStatus.ONGOING, BookingTransitionEvent.TOUR_COMPLETED,
                    BookingStatus.COMPLETED, Set.of("SYSTEM")),
            new TransitionRule(BookingStatus.DRAFT, BookingTransitionEvent.CANCEL, BookingStatus.CANCELLED,
                    Set.of("SCHOOL_REPRESENTATIVE", "SALES_STAFF", "TOUR_MANAGER")),
            new TransitionRule(BookingStatus.PENDING, BookingTransitionEvent.CANCEL, BookingStatus.CANCELLED,
                    Set.of("SCHOOL_REPRESENTATIVE", "SALES_STAFF", "TOUR_MANAGER")),
            new TransitionRule(BookingStatus.IN_CONSULTATION, BookingTransitionEvent.CANCEL, BookingStatus.CANCELLED,
                    Set.of("SCHOOL_REPRESENTATIVE", "SALES_STAFF", "TOUR_MANAGER")),
            new TransitionRule(BookingStatus.ACCEPTED, BookingTransitionEvent.TOUR_CANCELLED, BookingStatus.CANCELLED,
                    Set.of("TOUR_MANAGER", "ADMIN")),
            new TransitionRule(BookingStatus.CONFIRMED, BookingTransitionEvent.TOUR_CANCELLED, BookingStatus.CANCELLED,
                    Set.of("TOUR_MANAGER", "ADMIN")));

    private final AuditLogRepository auditLogRepository;
    private final ApplicationEventPublisher eventPublisher;

    public BookingStateMachineImpl(AuditLogRepository auditLogRepository,
            ApplicationEventPublisher eventPublisher) {
        this.auditLogRepository = auditLogRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public void transition(Booking booking, BookingTransitionEvent event, Set<String> actorRoles,
            UUID actorAccountId, String reason) {
        transition(booking, event, actorRoles, actorAccountId, reason, Map.of());
    }

    @Override
    public void transition(Booking booking, BookingTransitionEvent event, Set<String> actorRoles,
            UUID actorAccountId, String reason, Map<String, Object> auditPayload) {
        TransitionRule rule = RULES.stream()
                .filter(r -> r.from() == booking.getStatus() && r.event() == event)
                .findFirst()
                .orElseThrow(() -> new AppException(
                        "BKG_INVALID_STATUS_TRANSITION",
                        "Invalid booking status transition",
                        HttpStatus.CONFLICT));

        boolean actorAllowed = actorRoles.stream().anyMatch(rule.allowedRoles()::contains);
        if (!actorAllowed) {
            throw new AppException(
                    "BKG_ACCESS_DENIED",
                    "You do not have permission to perform this transition",
                    HttpStatus.FORBIDDEN);
        }

        BookingStatus fromStatus = booking.getStatus();
        booking.setStatus(rule.to());

        AuditLog log = AuditLog.of("BOOKING", "STATUS_CHANGE", actorAccountId, booking.getId(), "BOOKING");
        log.setFromStatus(fromStatus.name());
        log.setToStatus(rule.to().name());
        log.setReason(reason);
        log.setPayload(auditPayload == null ? Map.of() : Map.copyOf(auditPayload));
        auditLogRepository.save(log);
        eventPublisher.publishEvent(new BookingStatusChangedEvent(
                booking.getId(), fromStatus, rule.to(), event, actorAccountId, Instant.now(), reason));
    }
}
