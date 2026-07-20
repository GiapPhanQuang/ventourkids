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
            // SALES_STAFF được thêm cho kênh OFFLINE (ADR-ALT-02): accept CHỈ qua finalize hợp đồng
            // đã ký (contract-as-acceptance), reject = "ghi nhận trường từ chối" với lý do bắt buộc.
            // Guard theo Booking.channel nằm ở service layer — state machine chỉ biết role.
            new TransitionRule(BookingStatus.PROPOSAL_SENT, BookingTransitionEvent.PROPOSAL_ACCEPTED,
                    BookingStatus.ACCEPTED, Set.of("SCHOOL_REPRESENTATIVE", "SALES_STAFF")),
            new TransitionRule(BookingStatus.PROPOSAL_SENT, BookingTransitionEvent.PROPOSAL_REJECTED,
                    BookingStatus.IN_CONSULTATION, Set.of("SCHOOL_REPRESENTATIVE", "SALES_STAFF")),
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
            // ADR-ALT-02 (2026-07-09): không còn là "skip TM tạm thời" — duyệt hợp đồng đã chuyển lên
            // TRƯỚC khi ký (ContractStatus.APPROVED_FOR_SIGNING, routing có điều kiện trong
            // ContractServiceImpl.submitReview). Sau khi bản ký được đính (SIGNED), Sales finalize:
            // booking ACCEPTED → CONFIRMED bằng rule này. Với kênh OFFLINE, finalize chạy
            // PROPOSAL_ACCEPTED (rule ở trên) rồi rule này — 2 history riêng.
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
