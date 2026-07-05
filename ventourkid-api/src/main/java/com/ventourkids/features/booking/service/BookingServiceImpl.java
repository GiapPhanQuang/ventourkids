package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.BookingResponse;
import com.ventourkids.features.booking.dto.BookingStatusHistoryResponse;
import com.ventourkids.features.booking.dto.CreateBookingRequest;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingStatusHistoryRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class BookingServiceImpl implements BookingService {

    private final BookingRepository bookingRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final ContractRepository contractRepository;
    private final BookingStateMachine bookingStateMachine;
    private final BookingStatusHistoryRepository bookingStatusHistoryRepository;

    public BookingServiceImpl(BookingRepository bookingRepository,
            BookingVersionRepository bookingVersionRepository,
            ContractRepository contractRepository,
            BookingStateMachine bookingStateMachine,
            BookingStatusHistoryRepository bookingStatusHistoryRepository) {
        this.bookingRepository = bookingRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.contractRepository = contractRepository;
        this.bookingStateMachine = bookingStateMachine;
        this.bookingStatusHistoryRepository = bookingStatusHistoryRepository;
    }

    @Override
    @Transactional
    public BookingResponse create(CreateBookingRequest req, UUID actorProfileId, String actorRole, UUID actorAccountId) {
        if (!"SCHOOL_REPRESENTATIVE".equals(actorRole) && !"SALES_STAFF".equals(actorRole)) {
            // BR-02
            throw new AppException("BKG_ACCESS_DENIED", "Only School Representative or Sales Staff may create a booking",
                    HttpStatus.FORBIDDEN);
        }

        Booking booking = new Booking();
        booking.setTourPackageId(req.getTourPackageId());
        booking.setExpectedStudentCount(req.getExpectedStudentCount());
        booking.setTargetGrade(req.getTargetGrade());
        booking.setDesiredTourDate(req.getDesiredTourDate());
        booking.setSpecialRequirements(req.getSpecialRequirements());

        if ("SCHOOL_REPRESENTATIVE".equals(actorRole)) {
            booking.setSchoolRepresentativeProfileId(actorProfileId);
        } else {
            booking.setSalesStaffProfileId(actorProfileId);
            booking.setSchoolRepresentativeProfileId(req.getSchoolRepresentativeProfileId());
        }

        Booking saved = bookingRepository.save(booking);
        bookingStateMachine.transition(saved, BookingTransitionEvent.SUBMIT, Set.of(actorRole), actorAccountId, null);
        Booking submitted = bookingRepository.save(saved);
        return toResponse(submitted);
    }

    @Override
    public BookingResponse findById(UUID id, UUID actorProfileId, Set<String> actorRoles) {
        Booking booking = getOrThrow(id);
        assertOwnership(booking, actorProfileId, actorRoles);
        return toResponse(booking);
    }

    @Override
    public List<BookingResponse> findAll(UUID actorProfileId, Set<String> actorRoles) {
        List<Booking> bookings;
        if (actorRoles.contains("TOUR_MANAGER") || actorRoles.contains("ADMIN")) {
            bookings = bookingRepository.findAll();
        } else if (actorRoles.contains("SALES_STAFF")) {
            // Claimed by me + unclaimed PENDING bookings (no assignment rule exists — see
            // BookingRepository.findBySalesStaffProfileIdOrUnclaimed javadoc).
            bookings = bookingRepository.findBySalesStaffProfileIdOrUnclaimed(actorProfileId);
        } else {
            bookings = bookingRepository.findBySchoolRepresentativeProfileId(actorProfileId);
        }
        return bookings.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public BookingResponse claim(UUID id, UUID salesProfileId, UUID actorAccountId) {
        Booking booking = getOrThrow(id);
        booking.setSalesStaffProfileId(salesProfileId);
        bookingStateMachine.transition(booking, BookingTransitionEvent.CLAIM, Set.of("SALES_STAFF"), actorAccountId, null);
        return toResponse(bookingRepository.save(booking));
    }

    @Override
    @Transactional
    public BookingResponse confirm(UUID id, UUID tourManagerProfileId, UUID actorAccountId) {
        Booking booking = getOrThrow(id);

        List<BookingVersion> versions = bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(id);
        boolean hasApprovedContract = versions.stream()
                .findFirst()
                .map(BookingVersion::getId)
                .map(contractRepository::findByBookingVersion_Id)
                .orElseGet(List::of)
                .stream()
                .anyMatch(contract -> contract.getStatus() == ContractStatus.APPROVED);

        if (!hasApprovedContract) {
            // BR-13
            throw new AppException("BKG_CONTRACT_NOT_APPROVED",
                    "Booking's contract must be approved before confirming the tour instance", HttpStatus.CONFLICT);
        }

        bookingStateMachine.transition(booking, BookingTransitionEvent.TOUR_CONFIRMED,
                Set.of("TOUR_MANAGER"), actorAccountId, null);
        return toResponse(bookingRepository.save(booking));
    }

    @Override
    @Transactional
    public BookingResponse cancel(UUID id, String reason, Set<String> actorRoles, UUID actorAccountId) {
        Booking booking = getOrThrow(id);
        bookingStateMachine.transition(booking, BookingTransitionEvent.CANCEL, actorRoles, actorAccountId, reason);
        return toResponse(bookingRepository.save(booking));
    }

    @Override
    public List<BookingStatusHistoryResponse> findHistory(UUID bookingId, UUID actorProfileId, Set<String> actorRoles) {
        Booking booking = getOrThrow(bookingId);
        assertOwnership(booking, actorProfileId, actorRoles);
        return bookingStatusHistoryRepository.findByBooking_IdOrderByOccurredAtAsc(bookingId).stream()
                .map(h -> new BookingStatusHistoryResponse(h.getId(), h.getFromStatus(), h.getToStatus(),
                        h.getActorAccountId(), h.getReason(), h.getOccurredAt()))
                .toList();
    }

    private Booking getOrThrow(UUID id) {
        return bookingRepository.findById(id)
                .orElseThrow(() -> new AppException("BKG_BOOKING_NOT_FOUND", "Booking not found", HttpStatus.NOT_FOUND));
    }

    /** BR-49 — Sales Staff / School Rep may only access their own bookings; Tour Manager/Admin see all. */
    private void assertOwnership(Booking booking, UUID actorProfileId, Set<String> actorRoles) {
        if (actorRoles.contains("TOUR_MANAGER") || actorRoles.contains("ADMIN")) {
            return;
        }
        boolean owns = actorProfileId.equals(booking.getSchoolRepresentativeProfileId())
                || actorProfileId.equals(booking.getSalesStaffProfileId());
        if (!owns) {
            throw new AppException("BKG_ACCESS_DENIED", "You do not have access to this booking", HttpStatus.FORBIDDEN);
        }
    }

    private BookingResponse toResponse(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                booking.getStatus(),
                booking.getTourPackageId(),
                booking.getSchoolRepresentativeProfileId(),
                booking.getSalesStaffProfileId(),
                booking.getExpectedStudentCount(),
                booking.getTargetGrade(),
                booking.getDesiredTourDate(),
                booking.getSpecialRequirements(),
                booking.getCreatedAt(),
                booking.getUpdatedAt());
    }
}
