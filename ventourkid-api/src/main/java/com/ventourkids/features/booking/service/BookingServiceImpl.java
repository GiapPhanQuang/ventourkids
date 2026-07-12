package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.BookingResponse;
import com.ventourkids.features.booking.dto.BookingStatusHistoryResponse;
import com.ventourkids.features.booking.dto.CreateBookingRequest;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.entity.ProposalDecisionSource;
import com.ventourkids.features.booking.entity.BookingItineraryItem;
import com.ventourkids.features.booking.repository.BookingItineraryItemRepository;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingStatusHistoryRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.identity.entity.SalesStaffProfile;
import com.ventourkids.features.identity.repository.SalesStaffProfileRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.repository.ActivityRepository;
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
    private final SalesStaffProfileRepository salesStaffProfileRepository;
    private final ActivityRepository activityRepository;

    public BookingServiceImpl(BookingRepository bookingRepository,
            BookingVersionRepository bookingVersionRepository,
            ContractRepository contractRepository,
            BookingStateMachine bookingStateMachine,
            BookingStatusHistoryRepository bookingStatusHistoryRepository,
            BookingItineraryItemRepository bookingItineraryItemRepository,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            SalesStaffProfileRepository salesStaffProfileRepository,
            ActivityRepository activityRepository) {
        this.bookingRepository = bookingRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.contractRepository = contractRepository;
        this.bookingStateMachine = bookingStateMachine;
        this.bookingStatusHistoryRepository = bookingStatusHistoryRepository;
        this.bookingItineraryItemRepository = bookingItineraryItemRepository;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.salesStaffProfileRepository = salesStaffProfileRepository;
        this.activityRepository = activityRepository;
    }

    @Override
    @Transactional
    public BookingResponse create(CreateBookingRequest req, UUID actorProfileId, String actorRole, UUID actorAccountId) {
        if (!"SCHOOL_REPRESENTATIVE".equals(actorRole) && !"SALES_STAFF".equals(actorRole)) {
            // BR-02
            throw new AppException("BKG_ACCESS_DENIED", "Only School Representative or Sales Staff may create a booking",
                    HttpStatus.FORBIDDEN);
        }

        BookingChannel channel = req.getChannel() != null ? req.getChannel() : BookingChannel.ONLINE;
        if (channel == BookingChannel.OFFLINE) {
            // ADR-ALT-01: kênh OFFLINE chỉ do sale tạo hộ trường không dùng hệ thống.
            if (!"SALES_STAFF".equals(actorRole)) {
                throw new AppException("BKG_ACCESS_DENIED",
                        "Only Sales Staff may create an OFFLINE-channel booking", HttpStatus.FORBIDDEN);
            }
            if (req.getSchoolRepresentativeProfileId() == null) {
                throw new AppException("BKG_CONTACT_REQUIRED",
                        "An OFFLINE booking requires a school contact (managed representative profile)",
                        HttpStatus.BAD_REQUEST);
            }
        }

        Booking booking = new Booking();
        booking.setChannel(channel);
        booking.setTourPackageId(req.getTourPackageId());
        booking.setExpectedStudentCount(req.getExpectedStudentCount());
        booking.setTargetGrade(req.getTargetGrade());
        booking.setDesiredTourDate(req.getDesiredTourDate());
        booking.setSpecialRequirements(req.getSpecialRequirements());

        if ("SCHOOL_REPRESENTATIVE".equals(actorRole)) {
            booking.setSchoolRepresentativeProfileId(actorProfileId);
            // TEMPORARY (2026-07-08, user decision): no real assignment/routing rule exists yet, so a
            // school-rep-created booking is round-robin assigned to a Sales Staff at submission. This
            // lands the request in exactly one Sales Staff's queue (BookingRepository.findBySalesStaffProfileId)
            // instead of a shared unclaimed pool, so a Sales Staff never accidentally works a booking that
            // isn't theirs. May be null if no Sales Staff exists yet — then it stays unassigned.
            booking.setSalesStaffProfileId(nextSalesStaffRoundRobin());
        } else {
            // Sale tạo (cả ONLINE tạo hộ lẫn OFFLINE): sale tạo là sale sở hữu — không round-robin.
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
            // Only bookings round-robin assigned to me (no shared unclaimed pool anymore).
            bookings = bookingRepository.findBySalesStaffProfileId(actorProfileId);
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

    /**
     * ADR-ALT-02: sale ghi nhận hộ việc trường TỪ CHỐI đề xuất (kênh OFFLINE — trường quyết định
     * qua điện thoại/email). Lý do bắt buộc; version SENT → VOID (decisionSource=SALES_RECORDED);
     * booking quay lại IN_CONSULTATION. Chiều CHẤP NHẬN không có bản ghi nhận hộ tương ứng —
     * chấp nhận chỉ đi qua bản hợp đồng ký (contract-as-acceptance, ContractServiceImpl.finalize).
     */
    @Override
    @Transactional
    public BookingResponse recordRejection(UUID id, String reason, UUID salesProfileId, UUID actorAccountId) {
        if (reason == null || reason.isBlank()) {
            throw new AppException("BKG_REASON_REQUIRED",
                    "A reason is required when recording the school's rejection", HttpStatus.BAD_REQUEST);
        }
        Booking booking = getOrThrow(id);
        if (booking.getChannel() != BookingChannel.OFFLINE) {
            throw new AppException("BKG_CHANNEL_INVALID",
                    "Recording a rejection on behalf of the school is only allowed for OFFLINE bookings",
                    HttpStatus.CONFLICT);
        }
        if (!salesProfileId.equals(booking.getSalesStaffProfileId())) {
            throw new AppException("BKG_ACCESS_DENIED", "You are not assigned to this booking", HttpStatus.FORBIDDEN);
        }
        BookingVersion version = bookingVersionRepository
                .findByBooking_IdAndStatus(id, BookingVersionStatus.SENT)
                .orElseThrow(() -> new AppException("BKG_VERSION_NOT_FOUND",
                        "No SENT proposal exists to reject", HttpStatus.NOT_FOUND));

        version.setStatus(BookingVersionStatus.VOID);
        version.setDecisionSource(ProposalDecisionSource.SALES_RECORDED);
        version.setDecisionNote(reason);
        version.setDecidedAt(java.time.Instant.now());
        bookingVersionRepository.save(version);

        bookingStateMachine.transition(booking, BookingTransitionEvent.PROPOSAL_REJECTED,
                Set.of("SALES_STAFF"), actorAccountId, reason);
        return toResponse(bookingRepository.save(booking));
    }

    @Override
    @Transactional
    public BookingResponse decline(UUID id, UUID salesProfileId, UUID actorAccountId) {
        Booking booking = getOrThrow(id);
        if (!salesProfileId.equals(booking.getSalesStaffProfileId())) {
            throw new AppException("BKG_ACCESS_DENIED", "You are not assigned to this booking", HttpStatus.FORBIDDEN);
        }
        // Chỉ từ chối được booking chưa bắt đầu xử lý (còn PENDING); tạo đề xuất là đã "nhận" booking.
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new AppException("BKG_INVALID_STATUS_TRANSITION",
                    "Only a not-yet-handled (PENDING) booking can be declined", HttpStatus.CONFLICT);
        }
        UUID next = nextSalesStaffAfter(salesProfileId);
        if (next == null) {
            throw new AppException("BKG_NO_OTHER_SALES",
                    "No other sales staff to reassign this booking to", HttpStatus.CONFLICT);
        }
        booking.setSalesStaffProfileId(next);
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

    /**
     * BR-49 — Sales Staff / School Rep may only access their own bookings; Tour Manager/Admin see all.
     * Since bookings are round-robin assigned to a single Sales Staff at submission, a Sales Staff owns
     * a booking only when they are the assigned owner — no shared unclaimed pool is visible anymore.
     */
    private void assertOwnership(Booking booking, UUID actorProfileId, Set<String> actorRoles) {
        if (actorRoles.contains("TOUR_MANAGER") || actorRoles.contains("ADMIN")) {
            return;
        }
        boolean owns;
        if (actorRoles.contains("SALES_STAFF")) {
            owns = actorProfileId.equals(booking.getSalesStaffProfileId());
        } else {
            owns = actorProfileId.equals(booking.getSchoolRepresentativeProfileId());
        }
        if (!owns) {
            throw new AppException("BKG_ACCESS_DENIED", "You do not have access to this booking", HttpStatus.FORBIDDEN);
        }
    }

    /**
     * Picks the next Sales Staff in a stateless round-robin: the rotation index is the running count of
     * already-assigned bookings modulo the number of Sales Staff (ordered deterministically by creation).
     * Returns {@code null} when there is no Sales Staff to assign to — the booking then stays unassigned.
     */
    private UUID nextSalesStaffRoundRobin() {
        List<SalesStaffProfile> staff = salesStaffProfileRepository.findAllByOrderByCreatedAtAscIdAsc();
        if (staff.isEmpty()) {
            return null;
        }
        long assignedSoFar = bookingRepository.countBySalesStaffProfileIdNotNull();
        int index = (int) (assignedSoFar % staff.size());
        return staff.get(index).getId();
    }

    /**
     * The Sales Staff immediately after {@code currentSalesId} in the rotation — used when a Sales Staff
     * declines a booking. Returns {@code null} when there is no one else to hand it to (0 or 1 Sales Staff).
     */
    private UUID nextSalesStaffAfter(UUID currentSalesId) {
        List<SalesStaffProfile> staff = salesStaffProfileRepository.findAllByOrderByCreatedAtAscIdAsc();
        if (staff.size() <= 1) {
            return null;
        }
        int currentIndex = 0;
        for (int i = 0; i < staff.size(); i++) {
            if (staff.get(i).getId().equals(currentSalesId)) {
                currentIndex = i;
                break;
            }
        }
        return staff.get((currentIndex + 1) % staff.size()).getId();
    }

    private BookingResponse toResponse(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                computeDisplayName(booking),
                booking.getStatus(),
                booking.getChannel(),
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
