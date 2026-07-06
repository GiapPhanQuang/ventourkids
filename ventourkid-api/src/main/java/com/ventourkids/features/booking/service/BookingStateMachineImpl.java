package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingStatusHistory;
import com.ventourkids.features.booking.repository.BookingStatusHistoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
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
                    Set.of("SALES_STAFF")),
            new TransitionRule(BookingStatus.IN_CONSULTATION, BookingTransitionEvent.PROPOSAL_CREATED,
                    BookingStatus.PROPOSAL_SENT, Set.of("SALES_STAFF")),
            new TransitionRule(BookingStatus.PROPOSAL_SENT, BookingTransitionEvent.PROPOSAL_ACCEPTED,
                    BookingStatus.ACCEPTED, Set.of("SCHOOL_REPRESENTATIVE")),
            new TransitionRule(BookingStatus.PROPOSAL_SENT, BookingTransitionEvent.PROPOSAL_REJECTED,
                    BookingStatus.IN_CONSULTATION, Set.of("SCHOOL_REPRESENTATIVE")),
            new TransitionRule(BookingStatus.PROPOSAL_SENT, BookingTransitionEvent.PROPOSAL_EXPIRED,
                    BookingStatus.IN_CONSULTATION, Set.of("SYSTEM")),
            new TransitionRule(BookingStatus.ACCEPTED, BookingTransitionEvent.CONTRACT_UPLOADED,
                    BookingStatus.CONTRACT_UPLOADED, Set.of("SALES_STAFF")),
            new TransitionRule(BookingStatus.CONTRACT_UPLOADED, BookingTransitionEvent.CONTRACT_APPROVED,
                    BookingStatus.CONTRACT_APPROVED, Set.of("TOUR_MANAGER")),
            new TransitionRule(BookingStatus.CONTRACT_UPLOADED, BookingTransitionEvent.CONTRACT_REJECTED,
                    BookingStatus.ACCEPTED, Set.of("TOUR_MANAGER")),
            new TransitionRule(BookingStatus.CONTRACT_APPROVED, BookingTransitionEvent.TOUR_CONFIRMED,
                    BookingStatus.CONFIRMED, Set.of("TOUR_MANAGER")),
            // TEMPORARY (2026-07-06, user decision): Tour Manager contract approval is skipped for now.
            // After Sales Staff attaches the signed contract and finalizes, the booking goes straight
            // ACCEPTED → CONFIRMED (an OperationPlan stub is then created). Same TOUR_CONFIRMED event,
            // different from-state, so the normal CONTRACT_APPROVED→CONFIRMED (TOUR_MANAGER) rule above
            // is untouched — re-enabling manager approval later just means removing this one rule.
            new TransitionRule(BookingStatus.ACCEPTED, BookingTransitionEvent.TOUR_CONFIRMED,
                    BookingStatus.CONFIRMED, Set.of("SALES_STAFF")),
            new TransitionRule(BookingStatus.DRAFT, BookingTransitionEvent.CANCEL, BookingStatus.CANCELLED,
                    Set.of("SCHOOL_REPRESENTATIVE", "SALES_STAFF", "TOUR_MANAGER")),
            new TransitionRule(BookingStatus.PENDING, BookingTransitionEvent.CANCEL, BookingStatus.CANCELLED,
                    Set.of("SCHOOL_REPRESENTATIVE", "SALES_STAFF", "TOUR_MANAGER")),
            new TransitionRule(BookingStatus.IN_CONSULTATION, BookingTransitionEvent.CANCEL, BookingStatus.CANCELLED,
                    Set.of("SCHOOL_REPRESENTATIVE", "SALES_STAFF", "TOUR_MANAGER")));

    private final BookingStatusHistoryRepository bookingStatusHistoryRepository;

    public BookingStateMachineImpl(BookingStatusHistoryRepository bookingStatusHistoryRepository) {
        this.bookingStatusHistoryRepository = bookingStatusHistoryRepository;
    }

    @Override
    public void transition(Booking booking, BookingTransitionEvent event, Set<String> actorRoles,
            UUID actorAccountId, String reason) {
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

        BookingStatusHistory history = new BookingStatusHistory();
        history.setBooking(booking);
        history.setFromStatus(fromStatus);
        history.setToStatus(rule.to());
        history.setActorAccountId(actorAccountId);
        history.setReason(reason);
        bookingStatusHistoryRepository.save(history);
    }
}
