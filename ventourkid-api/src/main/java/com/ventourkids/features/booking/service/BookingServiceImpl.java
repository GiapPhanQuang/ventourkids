package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.BookingResponse;
import com.ventourkids.features.booking.dto.BookingStatusHistoryResponse;
import com.ventourkids.features.booking.dto.CreateBookingRequest;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.entity.BookingItineraryItem;
import com.ventourkids.features.booking.repository.BookingItineraryItemRepository;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingStatusHistoryRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class BookingServiceImpl implements BookingService {

    private final BookingRepository bookingRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final ContractRepository contractRepository;
    private final BookingStateMachine bookingStateMachine;
    private final BookingStatusHistoryRepository bookingStatusHistoryRepository;
    private final BookingItineraryItemRepository bookingItineraryItemRepository;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final ActivityRepository activityRepository;
    private final OperationPlanService operationPlanService;

    public BookingServiceImpl(BookingRepository bookingRepository,
            BookingVersionRepository bookingVersionRepository,
            ContractRepository contractRepository,
            BookingStateMachine bookingStateMachine,
            BookingStatusHistoryRepository bookingStatusHistoryRepository,
            BookingItineraryItemRepository bookingItineraryItemRepository,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            ActivityRepository activityRepository,
            OperationPlanService operationPlanService) {
        this.bookingRepository = bookingRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.contractRepository = contractRepository;
        this.bookingStateMachine = bookingStateMachine;
        this.bookingStatusHistoryRepository = bookingStatusHistoryRepository;
        this.bookingItineraryItemRepository = bookingItineraryItemRepository;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.activityRepository = activityRepository;
        this.operationPlanService = operationPlanService;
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
    @Transactional(readOnly = true)
    public BookingResponse findById(UUID id, UUID actorProfileId, Set<String> actorRoles) {
        Booking booking = getOrThrow(id);
        assertOwnership(booking, actorProfileId, actorRoles);
        return toResponse(booking);
    }

    @Override
    @Transactional(readOnly = true)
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
        BookingVersion latestVersion = versions.stream().findFirst().orElse(null);
        boolean hasApprovedContract = latestVersion != null
                && contractRepository.findByBookingVersion_Id(latestVersion.getId()).stream()
                        .anyMatch(contract -> contract.getStatus() == ContractStatus.APPROVED);

        if (!hasApprovedContract) {
            // BR-13
            throw new AppException("BKG_CONTRACT_NOT_APPROVED",
                    "Booking's contract must be approved before confirming the tour instance", HttpStatus.CONFLICT);
        }

        bookingStateMachine.transition(booking, BookingTransitionEvent.TOUR_CONFIRMED,
                Set.of("TOUR_MANAGER"), actorAccountId, null);
        Booking saved = bookingRepository.save(booking);
        operationPlanService.ensureForConfirmedBooking(saved.getId(), latestVersion.getId());
        return toResponse(saved);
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

    /**
     * BR-49 — Sales Staff / School Rep may only access their own bookings; Tour Manager/Admin see all.
     * Sales Staff may additionally view any unclaimed booking (salesStaffProfileId == null) — this
     * mirrors the "claimed by me or unclaimed" scope already used by findAll() (see
     * BookingRepository.findBySalesStaffProfileIdOrUnclaimed javadoc): a Sales Staff must be able to
     * open a queued booking's detail page to decide whether to claim it, not just see it in the list.
     */
    private void assertOwnership(Booking booking, UUID actorProfileId, Set<String> actorRoles) {
        if (actorRoles.contains("TOUR_MANAGER") || actorRoles.contains("ADMIN")) {
            return;
        }
        boolean owns;
        if (actorRoles.contains("SALES_STAFF")) {
            owns = booking.getSalesStaffProfileId() == null
                    || actorProfileId.equals(booking.getSalesStaffProfileId());
        } else {
            owns = actorProfileId.equals(booking.getSchoolRepresentativeProfileId());
        }
        if (!owns) {
            throw new AppException("BKG_ACCESS_DENIED", "You do not have access to this booking", HttpStatus.FORBIDDEN);
        }
    }

    private BookingResponse toResponse(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                computeDisplayName(booking),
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

    /**
     * Display name = school name + up to 2 notable destinations from the latest proposal's activities.
     * Null-safe: before any proposal exists it is just the school name; if the school can't be resolved
     * it falls back to the destinations, or null. Must run inside a read transaction (lazy School access).
     */
    private String computeDisplayName(Booking booking) {
        String schoolName = booking.getSchoolRepresentativeProfileId() == null ? null
                : schoolRepresentativeProfileRepository.findById(booking.getSchoolRepresentativeProfileId())
                        .map(p -> p.getSchool() != null ? p.getSchool().getName() : null)
                        .orElse(null);

        String destinations = latestProposalDestinations(booking.getId());

        if (schoolName != null && destinations != null) {
            return schoolName + " · " + destinations;
        }
        if (schoolName != null) {
            return schoolName;
        }
        return destinations; // may be null — FE shows a placeholder
    }

    /** Up to 2 distinct destination names from the newest booking version's itinerary activities. */
    private String latestProposalDestinations(UUID bookingId) {
        BookingVersion latest = bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(bookingId).stream()
                .findFirst().orElse(null);
        if (latest == null) {
            return null;
        }
        List<BookingItineraryItem> items =
                bookingItineraryItemRepository.findByBookingVersion_IdOrderByStartDatetimeAsc(latest.getId());
        if (items.isEmpty()) {
            return null;
        }
        Map<UUID, Activity> byId = activityRepository
                .findAllById(items.stream().map(BookingItineraryItem::getActivityId).toList())
                .stream().collect(Collectors.toMap(Activity::getId, a -> a));
        Set<String> names = new LinkedHashSet<>();
        for (BookingItineraryItem item : items) {
            Activity activity = byId.get(item.getActivityId());
            if (activity != null && activity.getDestination() != null) {
                names.add(activity.getDestination().getName());
            }
            if (names.size() >= 2) {
                break;
            }
        }
        return names.isEmpty() ? null : String.join(", ", names);
    }
}
