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
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class BookingVersionServiceImpl implements BookingVersionService {

    /** Sentinel actor id recorded on BookingStatusHistory for system-triggered transitions (BR-118). */
    public static final UUID SYSTEM_ACTOR_ID = new UUID(0L, 0L);

    private final BookingRepository bookingRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final BookingStateMachine bookingStateMachine;

    public BookingVersionServiceImpl(BookingRepository bookingRepository,
            BookingVersionRepository bookingVersionRepository,
            BookingStateMachine bookingStateMachine) {
        this.bookingRepository = bookingRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.bookingStateMachine = bookingStateMachine;
    }

    @Override
    @Transactional
    public BookingVersionResponse createProposal(UUID bookingId, CreateProposalRequest req, UUID salesProfileId,
            UUID actorAccountId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException("BKG_BOOKING_NOT_FOUND", "Booking not found", HttpStatus.NOT_FOUND));

        // BR-08
        if (booking.getStatus() != BookingStatus.PENDING && booking.getStatus() != BookingStatus.IN_CONSULTATION) {
            throw new AppException("BKG_INVALID_STATUS_TRANSITION",
                    "Booking must be PENDING or IN_CONSULTATION to create a proposal", HttpStatus.CONFLICT);
        }

        // BR-10
        if (bookingVersionRepository.findByBooking_IdAndStatus(bookingId, BookingVersionStatus.SENT).isPresent()) {
            throw new AppException("BKG_PROPOSAL_ALREADY_ACTIVE",
                    "An active proposal already exists for this booking", HttpStatus.CONFLICT);
        }

        int nextVersionNo = bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(bookingId).stream()
                .findFirst()
                .map(v -> v.getVersionNo() + 1)
                .orElse(1);

        BookingVersion version = new BookingVersion();
        version.setBooking(booking);
        version.setVersionNo(nextVersionNo);
        version.setNumberOfStudents(req.getNumberOfStudents());
        version.setNumberOfTourGuides(req.getNumberOfTourGuides());
        version.setNumberOfTrackers(req.getNumberOfTrackers());
        version.setPricePerStudent(req.getPricePerStudent());
        version.setDepositAmount(req.getDepositAmount());
        version.setPaymentDueDate(req.getPaymentDueDate());
        version.setProposalValidUntil(req.getProposalValidUntil());
        version.setPaymentTerms(req.getPaymentTerms());
        version.setStatus(BookingVersionStatus.SENT);

        BookingVersion saved = bookingVersionRepository.save(version);
        bookingStateMachine.transition(booking, BookingTransitionEvent.PROPOSAL_CREATED,
                Set.of("SALES_STAFF"), actorAccountId, null);
        bookingRepository.save(booking);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public BookingVersionResponse accept(UUID versionId, UUID schoolRepProfileId, UUID actorAccountId) {
        BookingVersion version = getOrThrow(versionId);
        assertMutable(version);

        version.setStatus(BookingVersionStatus.ACCEPTED); // BR-112 — from here on, immutable
        BookingVersion saved = bookingVersionRepository.save(version);

        bookingStateMachine.transition(version.getBooking(), BookingTransitionEvent.PROPOSAL_ACCEPTED,
                Set.of("SCHOOL_REPRESENTATIVE"), actorAccountId, null);
        bookingRepository.save(version.getBooking());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public BookingVersionResponse reject(UUID versionId, String reason, UUID schoolRepProfileId, UUID actorAccountId) {
        BookingVersion version = getOrThrow(versionId);
        assertMutable(version);

        version.setStatus(BookingVersionStatus.VOID); // BR-110
        BookingVersion saved = bookingVersionRepository.save(version);

        bookingStateMachine.transition(version.getBooking(), BookingTransitionEvent.PROPOSAL_REJECTED,
                Set.of("SCHOOL_REPRESENTATIVE"), actorAccountId, reason);
        bookingRepository.save(version.getBooking());
        return toResponse(saved);
    }

    @Override
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void expireOverdueProposals() {
        List<BookingVersion> overdue = bookingVersionRepository
                .findByStatusAndProposalValidUntilBefore(BookingVersionStatus.SENT, LocalDate.now());

        for (BookingVersion version : overdue) {
            version.setStatus(BookingVersionStatus.VOID); // BR-110
            bookingVersionRepository.save(version);

            bookingStateMachine.transition(version.getBooking(), BookingTransitionEvent.PROPOSAL_EXPIRED,
                    Set.of("SYSTEM"), SYSTEM_ACTOR_ID, "Proposal expired — past proposalValidUntil");
            bookingRepository.save(version.getBooking());
        }
    }

    @Override
    public BookingVersionResponse findActiveOrLatest(UUID bookingId, UUID actorProfileId, Set<String> actorRoles) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException("BKG_BOOKING_NOT_FOUND", "Booking not found", HttpStatus.NOT_FOUND));

        boolean owns = actorRoles.contains("TOUR_MANAGER") || actorRoles.contains("ADMIN")
                || actorProfileId.equals(booking.getSchoolRepresentativeProfileId())
                || actorProfileId.equals(booking.getSalesStaffProfileId());
        if (!owns) {
            throw new AppException("BKG_ACCESS_DENIED", "You do not have access to this booking", HttpStatus.FORBIDDEN);
        }

        List<BookingVersion> versions = bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(bookingId);
        BookingVersion active = versions.stream()
                .filter(v -> v.getStatus() == BookingVersionStatus.SENT)
                .findFirst()
                .orElseGet(() -> versions.stream().findFirst().orElse(null));

        if (active == null) {
            throw new AppException("BKG_VERSION_NOT_FOUND", "No proposal exists for this booking", HttpStatus.NOT_FOUND);
        }
        return toResponse(active);
    }

    private BookingVersion getOrThrow(UUID versionId) {
        return bookingVersionRepository.findById(versionId)
                .orElseThrow(() -> new AppException("BKG_VERSION_NOT_FOUND", "Booking version not found",
                        HttpStatus.NOT_FOUND));
    }

    /** BR-112 — an ACCEPTED version can never be mutated again. */
    private void assertMutable(BookingVersion version) {
        if (version.getStatus() != BookingVersionStatus.SENT) {
            throw new AppException("BKG_PROPOSAL_NOT_MUTABLE", "Accepted proposal cannot be modified",
                    HttpStatus.CONFLICT);
        }
    }

    private BookingVersionResponse toResponse(BookingVersion version) {
        return new BookingVersionResponse(
                version.getId(),
                version.getBooking() != null ? version.getBooking().getId() : null,
                version.getVersionNo(),
                version.getStatus(),
                version.getPricePerStudent(),
                version.getDepositAmount(),
                version.getPaymentDueDate(),
                version.getProposalValidUntil(),
                version.getPaymentTerms(),
                version.getCreatedAt(),
                version.getUpdatedAt());
    }
}
