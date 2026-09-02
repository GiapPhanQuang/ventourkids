package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.BookingVersionResponse;
import com.ventourkids.features.booking.dto.CreateProposalRequest;
import com.ventourkids.features.booking.dto.ProposalTemplateResponse;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingItineraryItem;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.BookingVersionVehicle;
import com.ventourkids.features.booking.pricing.ProposalMoney;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import com.ventourkids.management.tourcatalog.repository.TourPackageItineraryItemRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class BookingVersionServiceImpl implements BookingVersionService {

    private final BookingRepository bookingRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final ActivityRepository activityRepository;
    private final BookingStateMachine bookingStateMachine;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final TourPackageRepository tourPackageRepository;
    private final TourPackageItineraryItemRepository tourPackageItineraryItemRepository;
    private final OperationPlanService operationPlanService;

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    public BookingVersionServiceImpl(BookingRepository bookingRepository,
            BookingVersionRepository bookingVersionRepository,
            ActivityRepository activityRepository,
            BookingStateMachine bookingStateMachine,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            TourPackageRepository tourPackageRepository,
            TourPackageItineraryItemRepository tourPackageItineraryItemRepository,
            OperationPlanService operationPlanService) {
        this.bookingRepository = bookingRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.activityRepository = activityRepository;
        this.bookingStateMachine = bookingStateMachine;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.tourPackageRepository = tourPackageRepository;
        this.tourPackageItineraryItemRepository = tourPackageItineraryItemRepository;
        this.operationPlanService = operationPlanService;
    }

    @Override
    @Transactional(readOnly = true)
    public ProposalTemplateResponse getProposalTemplate(UUID bookingId, UUID salesProfileId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException("BKG_BOOKING_NOT_FOUND", "Booking not found", HttpStatus.NOT_FOUND));
        if (!salesProfileId.equals(booking.getSalesStaffProfileId())) {
            throw new AppException("BKG_ACCESS_DENIED", "You are not assigned to this booking", HttpStatus.FORBIDDEN);
        }
        if (booking.getTourPackageId() == null) {
            return new ProposalTemplateResponse(null, null, null, List.of());
        }
        TourPackage tourPackage = tourPackageRepository.findById(booking.getTourPackageId())
                .orElseThrow(() -> new AppException("PKG_TOURPACKAGE_NOT_FOUND", "Tour package not found", HttpStatus.NOT_FOUND));
        List<ProposalTemplateResponse.ItineraryItem> itineraryItems = tourPackageItineraryItemRepository
                .findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(tourPackage.getId())
                .stream()
                .map(item -> toProposalTemplateItem(item, booking.getDesiredTourDate()))
                .toList();
        return new ProposalTemplateResponse(
                tourPackage.getId(), tourPackage.getName(), tourPackage.getBasePrice(), itineraryItems);
    }

    private ProposalTemplateResponse.ItineraryItem toProposalTemplateItem(TourPackageItineraryItem item,
            java.time.LocalDate desiredTourDate) {
        ActivityKind kind = item.getKind() == null ? ActivityKind.NORMAL : item.getKind();
        boolean hasActivity = kind == ActivityKind.NORMAL && item.getActivity() != null;
        Instant startDatetime = materializePackageSchedule(desiredTourDate, item.getDayNo(), item.getTimeOfDay());
        return new ProposalTemplateResponse.ItineraryItem(
                item.getId(),
                kind,
                hasActivity ? item.getActivity().getId() : null,
                hasActivity ? item.getActivity().getName() : null,
                hasActivity ? item.getActivity().getDestination().getName() : null,
                startDatetime,
                item.getTitle(),
                item.getDescription(),
                hasActivity ? item.getActivity().getDetail() : null);
    }

    /** Package dayNo (1-based) + timeOfDay → absolute Instant on the booking's desired tour date (VN). */
    private Instant materializePackageSchedule(java.time.LocalDate desiredTourDate, int dayNo, LocalTime timeOfDay) {
        if (desiredTourDate == null || timeOfDay == null) {
            return null;
        }
        int offset = Math.max(dayNo, 1) - 1;
        return desiredTourDate.plusDays(offset).atTime(timeOfDay).atZone(ZONE_VN).toInstant();
    }

    @Override
    @Transactional
    public BookingVersionResponse createProposal(UUID bookingId, CreateProposalRequest req, UUID salesProfileId,
            UUID actorAccountId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException("BKG_BOOKING_NOT_FOUND", "Booking not found", HttpStatus.NOT_FOUND));

        // Chỉ NV kinh doanh đã nhận (claim) hoặc tự tạo booking mới được tạo đề xuất.
        if (!salesProfileId.equals(booking.getSalesStaffProfileId())) {
            throw new AppException("BKG_ACCESS_DENIED", "You are not assigned to this booking", HttpStatus.FORBIDDEN);
        }

        // BR-08 — booking phải đang chờ xử lý (sẽ tự nhận bên dưới) hoặc đang tư vấn (sau khi đề xuất trước bị từ chối).
        if (booking.getStatus() != BookingStatus.PENDING && booking.getStatus() != BookingStatus.IN_CONSULTATION) {
            throw new AppException("BKG_INVALID_STATUS_TRANSITION",
                    "Booking must be PENDING or IN_CONSULTATION to create a proposal", HttpStatus.CONFLICT);
        }

        // BR-10
        if (bookingVersionRepository.findByBooking_IdAndStatus(bookingId, BookingVersionStatus.SENT).isPresent()) {
            throw new AppException("BKG_PROPOSAL_ALREADY_ACTIVE",
                    "An active proposal already exists for this booking", HttpStatus.CONFLICT);
        }

        // Không còn bước "nhận xử lý" riêng: tạo đề xuất từ booking PENDING = tự nhận booking (CLAIM →
        // IN_CONSULTATION). Máy trạng thái tự xác thực tính hợp lệ của bước chuyển này.
        if (booking.getStatus() == BookingStatus.PENDING) {
            bookingStateMachine.transition(booking, BookingTransitionEvent.CLAIM,
                    Set.of("SALES_STAFF"), actorAccountId, null);
        }

        int nextVersionNo = bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(bookingId).stream()
                .findFirst()
                .map(v -> v.getVersionNo() + 1)
                .orElse(1);

        BookingVersion version = new BookingVersion();
        version.setBooking(booking);
        version.setVersionNo(nextVersionNo);
        // Seat+snapshot (thảo luận 2026-07-12): "ai đứng tên đề xuất" đông lạnh tại thời điểm gửi —
        // profile là dữ liệu SỐNG (đổi khi trường bàn giao người đại diện), tài liệu giữ người tại
        // thời điểm. 3 cột này có sẵn từ erd_v1 nhưng trước nay chưa được điền. Gender không có
        // trên profile — để null cho tới khi form đăng ký thu thập.
        if (booking.getSchoolRepresentativeProfileId() != null) {
            schoolRepresentativeProfileRepository.findById(booking.getSchoolRepresentativeProfileId())
                    .ifPresent(profile -> {
                        version.setRepresentativeFullName(profile.getFullName());
                        version.setPositionTitle(profile.getPositionTitle());
                    });
        }
        version.setNumberOfStudents(req.getNumberOfStudents());
        version.setNumberOfTeachers(req.getNumberOfTeachers());
        version.setNumberOfParents(req.getNumberOfParents());
        version.setPricePerStudent(req.getPricePerStudent());
        version.setPricePerTeacher(ProposalMoney.nz(req.getPricePerTeacher()));
        version.setPricePerParent(ProposalMoney.nz(req.getPricePerParent()));
        version.setDepositPercent(req.getDepositPercent());
        version.setDepositAmount(computeDepositAmount(req));
        version.setOtherInfo(req.getOtherInfo());
        version.setStatus(BookingVersionStatus.SENT);

        version.setItineraryItems(new java.util.ArrayList<>(resolveItineraryItems(booking, req)));
        injectSchoolSlots(version, booking);
        finalizeItineraryItems(version.getItineraryItems());

        BookingVersion saved = bookingVersionRepository.save(version);
        bookingStateMachine.transition(booking, BookingTransitionEvent.PROPOSAL_CREATED,
                Set.of("SALES_STAFF"), actorAccountId, null);
        bookingRepository.save(booking);
        return toResponse(saved);
    }

    private Activity validateActivity(UUID activityId) {
        Activity activity = activityRepository.findById(activityId)
                .orElseThrow(() -> new AppException("PKG_ACTIVITY_NOT_FOUND",
                        "Referenced activity not found", HttpStatus.NOT_FOUND));
        if (activity.getStatus() != ActivityStatus.ACTIVE
                || activity.getDestination() == null
                || activity.getDestination().getStatus() != DestinationStatus.ACTIVE) {
            throw new AppException("PKG_ACTIVITY_NOT_USABLE",
                    "Activity is not usable (inactive activity or inactive destination)", HttpStatus.CONFLICT);
        }
        return activity;
    }

    /**
     * With a tour package: client sends the chosen NORMAL stops (keep / add / omit=remove)
     * plus optional PICKUP/DROPOFF time overlays. Without a package: NORMAL stops stay disallowed.
     */
    private List<BookingItineraryItem> resolveItineraryItems(Booking booking, CreateProposalRequest req) {
        List<CreateProposalRequest.ItineraryItem> requestItems = req.getItineraryItems();
        if (booking.getTourPackageId() != null) {
            return buildItineraryFromTourPackage(booking, requestItems);
        }
        rejectManualNormalItems(requestItems);
        return requestItems == null || requestItems.isEmpty()
                ? new ArrayList<>()
                : buildItineraryFromRequest(requestItems);
    }

    private void rejectManualNormalItems(List<CreateProposalRequest.ItineraryItem> requestItems) {
        if (requestItems == null) {
            return;
        }
        boolean hasManualNormalItem = requestItems.stream().anyMatch(item ->
                item.getKind() == null || item.getKind() == ActivityKind.NORMAL);
        if (hasManualNormalItem) {
            throw new AppException("BKG_PROPOSAL_MANUAL_ITINERARY_NOT_ALLOWED",
                    "Proposal itinerary is seeded from the tour package", HttpStatus.BAD_REQUEST);
        }
    }

    private List<BookingItineraryItem> buildItineraryFromRequest(List<CreateProposalRequest.ItineraryItem> requestItems) {
        List<BookingItineraryItem> out = new ArrayList<>();
        for (CreateProposalRequest.ItineraryItem item : requestItems) {
            ActivityKind kind = item.getKind() != null ? item.getKind() : ActivityKind.NORMAL;
            BookingItineraryItem entity = new BookingItineraryItem();
            entity.setKind(kind);
            entity.setActivityId(null);
            entity.setStartDatetime(item.getStartDatetime());
            entity.setTitle(resolveItemTitle(item.getTitle(), kind, null));
            entity.setDescription(item.getDescription());
            out.add(entity);
        }
        return out;
    }

    private List<BookingItineraryItem> buildItineraryFromTourPackage(Booking booking,
            List<CreateProposalRequest.ItineraryItem> requestItems) {
        UUID packageId = booking.getTourPackageId();
        if (packageId == null) {
            return List.of();
        }
        tourPackageRepository.findById(packageId)
                .orElseThrow(() -> new AppException("PKG_TOURPACKAGE_NOT_FOUND",
                        "Tour package not found for booking", HttpStatus.NOT_FOUND));

        List<TourPackageItineraryItem> packageItems = tourPackageItineraryItemRepository
                .findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(packageId);
        Map<UUID, TourPackageItineraryItem> packageById = packageItems.stream()
                .collect(Collectors.toMap(TourPackageItineraryItem::getId, item -> item, (a, b) -> a));
        Set<UUID> packageNormalIds = packageItems.stream()
                .filter(item -> packageItemKind(item) == ActivityKind.NORMAL)
                .map(TourPackageItineraryItem::getId)
                .collect(Collectors.toSet());

        Instant pickupOverride = overlaySchoolSlotTime(requestItems, ActivityKind.PICKUP);
        Instant dropoffOverride = overlaySchoolSlotTime(requestItems, ActivityKind.DROPOFF);

        List<CreateProposalRequest.ItineraryItem> normalRequests = requestItems == null ? List.of()
                : requestItems.stream()
                        .filter(item -> (item.getKind() == null ? ActivityKind.NORMAL : item.getKind()) == ActivityKind.NORMAL)
                        .toList();
        if (normalRequests.isEmpty()) {
            throw new AppException("BKG_PROPOSAL_ITINERARY_REQUIRED",
                    "Proposal must include at least one NORMAL itinerary stop", HttpStatus.BAD_REQUEST);
        }

        Set<UUID> seenPackageIds = new java.util.HashSet<>();
        List<BookingItineraryItem> out = new ArrayList<>();
        for (CreateProposalRequest.ItineraryItem requestItem : normalRequests) {
            UUID packageItemId = requestItem.getPackageItineraryItemId();
            if (packageItemId != null) {
                if (!packageNormalIds.contains(packageItemId) || !seenPackageIds.add(packageItemId)) {
                    throw new AppException("BKG_PROPOSAL_MANUAL_ITINERARY_NOT_ALLOWED",
                            "Normal itinerary changes must reference a unique package item", HttpStatus.BAD_REQUEST);
                }
                TourPackageItineraryItem pkgItem = packageById.get(packageItemId);
                out.add(mapKeptPackageNormal(booking, pkgItem, requestItem));
                continue;
            }
            if (requestItem.getActivityId() == null) {
                throw new AppException("BKG_PROPOSAL_MANUAL_ITINERARY_NOT_ALLOWED",
                        "Added NORMAL stops require activityId", HttpStatus.BAD_REQUEST);
            }
            out.add(mapAddedNormal(requestItem));
        }

        // Keep package PICKUP/DROPOFF rows when present so titles/schedule defaults stay aligned;
        // request overlays still win for times. Missing slots are injected later.
        for (TourPackageItineraryItem pkgItem : packageItems) {
            ActivityKind kind = packageItemKind(pkgItem);
            if (kind != ActivityKind.PICKUP && kind != ActivityKind.DROPOFF) {
                continue;
            }
            Instant override = kind == ActivityKind.PICKUP ? pickupOverride : dropoffOverride;
            out.add(mapPackageSchoolSlot(booking, pkgItem, override));
        }
        if (pickupOverride != null && out.stream().noneMatch(item -> item.getKind() == ActivityKind.PICKUP)) {
            out.add(schoolSlotItem(ActivityKind.PICKUP, pickupOverride));
        }
        if (dropoffOverride != null && out.stream().noneMatch(item -> item.getKind() == ActivityKind.DROPOFF)) {
            out.add(schoolSlotItem(ActivityKind.DROPOFF, dropoffOverride));
        }
        return out;
    }

    private static ActivityKind packageItemKind(TourPackageItineraryItem item) {
        return item.getKind() != null ? item.getKind() : ActivityKind.NORMAL;
    }

    private BookingItineraryItem mapKeptPackageNormal(Booking booking, TourPackageItineraryItem pkgItem,
            CreateProposalRequest.ItineraryItem overlay) {
        if (pkgItem.getActivity() == null) {
            throw new AppException("PKG_ITINERARY_INCOMPLETE",
                    "Package NORMAL stop missing activity", HttpStatus.CONFLICT);
        }
        Activity activity = validateActivity(pkgItem.getActivity().getId());
        BookingItineraryItem entity = new BookingItineraryItem();
        entity.setKind(ActivityKind.NORMAL);
        entity.setActivityId(activity.getId());
        entity.setPackageItineraryItemId(pkgItem.getId());
        entity.setOrigin(BookingItineraryItem.ORIGIN_PACKAGE);
        entity.setTitle(resolveItemTitle(overlay.getTitle() != null ? overlay.getTitle() : pkgItem.getTitle(),
                ActivityKind.NORMAL, activity));
        entity.setDescription(overlay.getDescription() != null ? overlay.getDescription() : pkgItem.getDescription());
        Instant start = overlay.getStartDatetime() != null
                ? overlay.getStartDatetime()
                : materializePackageSchedule(booking.getDesiredTourDate(), pkgItem.getDayNo(), pkgItem.getTimeOfDay());
        entity.setStartDatetime(start);
        return entity;
    }

    private BookingItineraryItem mapAddedNormal(CreateProposalRequest.ItineraryItem requestItem) {
        Activity activity = validateActivity(requestItem.getActivityId());
        BookingItineraryItem entity = new BookingItineraryItem();
        entity.setKind(ActivityKind.NORMAL);
        entity.setActivityId(activity.getId());
        entity.setPackageItineraryItemId(null);
        entity.setOrigin(BookingItineraryItem.ORIGIN_ADDED);
        entity.setTitle(resolveItemTitle(requestItem.getTitle(), ActivityKind.NORMAL, activity));
        entity.setDescription(requestItem.getDescription());
        entity.setStartDatetime(requestItem.getStartDatetime());
        return entity;
    }

    private BookingItineraryItem mapPackageSchoolSlot(Booking booking, TourPackageItineraryItem pkgItem,
            Instant timeOverride) {
        ActivityKind kind = packageItemKind(pkgItem);
        BookingItineraryItem entity = new BookingItineraryItem();
        entity.setKind(kind);
        entity.setActivityId(null);
        entity.setPackageItineraryItemId(pkgItem.getId());
        entity.setTitle(resolveItemTitle(pkgItem.getTitle(), kind, null));
        entity.setDescription(pkgItem.getDescription());
        Instant start = timeOverride != null
                ? timeOverride
                : materializePackageSchedule(booking.getDesiredTourDate(), pkgItem.getDayNo(), pkgItem.getTimeOfDay());
        entity.setStartDatetime(start);
        return entity;
    }

    private BookingItineraryItem schoolSlotItem(ActivityKind kind, Instant startDatetime) {
        BookingItineraryItem entity = new BookingItineraryItem();
        entity.setKind(kind);
        entity.setActivityId(null);
        entity.setStartDatetime(startDatetime);
        entity.setTitle(resolveItemTitle(null, kind, null));
        return entity;
    }

    private Instant overlaySchoolSlotTime(List<CreateProposalRequest.ItineraryItem> overlay, ActivityKind kind) {
        if (overlay == null) {
            return null;
        }
        return overlay.stream()
                .filter(item -> kind.equals(item.getKind()))
                .map(CreateProposalRequest.ItineraryItem::getStartDatetime)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private String resolveItemTitle(String explicitTitle, ActivityKind kind, Activity activity) {
        if (explicitTitle != null && !explicitTitle.isBlank()) {
            return explicitTitle.trim();
        }
        if (kind == ActivityKind.PICKUP) {
            return "Đón học sinh tại trường";
        }
        if (kind == ActivityKind.DROPOFF) {
            return "Trả học sinh tại trường";
        }
        if (activity != null && activity.getName() != null && !activity.getName().isBlank()) {
            return activity.getName();
        }
        return null;
    }

    /** Gán id, sortOrder, title fallback — op-plan seed đọc các field này. */
    private void finalizeItineraryItems(List<BookingItineraryItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        List<UUID> activityIds = items.stream()
                .map(BookingItineraryItem::getActivityId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, Activity> activitiesById = activityIds.isEmpty()
                ? Map.of()
                : activityRepository.findAllById(activityIds).stream()
                        .collect(Collectors.toMap(Activity::getId, activity -> activity));

        for (BookingItineraryItem item : items) {
            if (item.getId() == null) {
                item.setId(UUID.randomUUID());
            }
            Activity activity = item.getActivityId() != null ? activitiesById.get(item.getActivityId()) : null;
            item.setTitle(resolveItemTitle(item.getTitle(), item.getKind(), activity));
        }

        items.sort(Comparator
                .comparingInt((BookingItineraryItem item) -> kindRank(item.getKind()))
                .thenComparing(item -> item.getStartDatetime() != null ? item.getStartDatetime() : Instant.MIN));
        for (int i = 0; i < items.size(); i++) {
            items.get(i).setSortOrder(i);
        }
    }

    private static int kindRank(ActivityKind kind) {
        if (kind == ActivityKind.PICKUP) {
            return 0;
        }
        if (kind == ActivityKind.DROPOFF) {
            return 2;
        }
        return 1;
    }

    /**
     * Đảm bảo đề xuất có slot đón (đầu) + trả (cuối) tại trường. Idempotent:
     * nếu FE đã gửi kèm theo {@link ActivityKind} thì không chèn trùng. Giờ mặc định khi tự chèn:
     * ngày đi 06:30 (đón) và 18:00 (trả); không có ngày → now().
     */
    private void injectSchoolSlots(BookingVersion version, Booking booking) {
        Set<ActivityKind> present = version.getItineraryItems().stream()
                .map(BookingItineraryItem::getKind)
                .collect(Collectors.toSet());
        if (!present.contains(ActivityKind.PICKUP)) {
            addSchoolSlot(version, ActivityKind.PICKUP, anchorTime(booking, LocalTime.of(6, 30)));
        }
        if (!present.contains(ActivityKind.DROPOFF)) {
            addSchoolSlot(version, ActivityKind.DROPOFF, anchorTime(booking, LocalTime.of(18, 0)));
        }
    }

    private Instant anchorTime(Booking booking, LocalTime time) {
        return booking.getDesiredTourDate() != null
                ? booking.getDesiredTourDate().atTime(time).atZone(ZONE_VN).toInstant()
                : Instant.now();
    }

    private void addSchoolSlot(BookingVersion version, ActivityKind kind, Instant startDatetime) {
        BookingItineraryItem entity = new BookingItineraryItem();
        entity.setId(UUID.randomUUID());
        entity.setKind(kind);
        entity.setActivityId(null);
        entity.setStartDatetime(startDatetime);
        version.getItineraryItems().add(entity);
    }

    /** depositAmount = expected total (HS+GV+PH) × depositPercent/100 (2dp), computed server-side. */
    private BigDecimal computeDepositAmount(CreateProposalRequest req) {
        BigDecimal total = ProposalMoney.expectedTotal(
                req.getNumberOfStudents(), req.getPricePerStudent(),
                req.getNumberOfTeachers(), req.getPricePerTeacher(),
                req.getNumberOfParents(), req.getPricePerParent());
        return total.multiply(req.getDepositPercent())
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    @Override
    @Transactional
    public BookingVersionResponse accept(UUID versionId, UUID schoolRepProfileId, UUID actorAccountId) {
        BookingVersion version = getOrThrow(versionId);
        assertCanView(version.getBooking(), schoolRepProfileId, Set.of("SCHOOL_REPRESENTATIVE"));
        assertOnlineProposalDecision(version.getBooking());
        assertMutable(version);

        version.setStatus(BookingVersionStatus.ACCEPTED); // BR-112 — from here on, immutable
        version.setDecisionSource(com.ventourkids.features.booking.entity.ProposalDecisionSource.SCHOOL_ONLINE);
        version.setDecidedAt(java.time.Instant.now());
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
        assertCanView(version.getBooking(), schoolRepProfileId, Set.of("SCHOOL_REPRESENTATIVE"));
        assertOnlineProposalDecision(version.getBooking());
        assertMutable(version);

        version.setStatus(BookingVersionStatus.VOID); // BR-110
        version.setDecisionSource(com.ventourkids.features.booking.entity.ProposalDecisionSource.SCHOOL_ONLINE);
        version.setDecisionNote(reason);
        version.setDecidedAt(java.time.Instant.now());
        BookingVersion saved = bookingVersionRepository.save(version);

        bookingStateMachine.transition(version.getBooking(), BookingTransitionEvent.PROPOSAL_REJECTED,
                Set.of("SCHOOL_REPRESENTATIVE"), actorAccountId, reason);
        bookingRepository.save(version.getBooking());
        return toResponse(saved);
    }

    /**
     * ADR-ALT-02 / BR-ALT-04: kênh OFFLINE — chấp nhận chỉ qua hợp đồng ký; từ chối chỉ qua
     * {@code BookingService.recordRejection} (sale ghi nhận hộ). School rep không được quyết định trên web.
     */
    private void assertOnlineProposalDecision(Booking booking) {
        if (booking.getChannel() == BookingChannel.OFFLINE) {
            throw new AppException("BKG_CHANNEL_INVALID",
                    "OFFLINE bookings: accept via signed contract; reject via Sales phone proxy — not school web decision",
                    HttpStatus.CONFLICT);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public BookingVersionResponse findActiveOrLatest(UUID bookingId, UUID actorProfileId, Set<String> actorRoles) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException("BKG_BOOKING_NOT_FOUND", "Booking not found", HttpStatus.NOT_FOUND));

        assertCanView(booking, actorProfileId, actorRoles);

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

    @Override
    @Transactional(readOnly = true)
    public List<BookingVersionResponse> findAllVersions(UUID bookingId, UUID actorProfileId, Set<String> actorRoles) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException("BKG_BOOKING_NOT_FOUND", "Booking not found", HttpStatus.NOT_FOUND));

        assertCanView(booking, actorProfileId, actorRoles);

        return bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(bookingId).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Quyền xem đề xuất: TM/Admin, sale được gán, seat tạo booking, hoặc seat CÙNG TRƯỜNG
     * (seat+snapshot — trường bàn giao người đại diện thì seat mới vẫn xem được đề xuất cũ;
     * booking cũ chưa backfill school_id → fallback so profileId như trước).
     */
    private void assertCanView(Booking booking, UUID actorProfileId, Set<String> actorRoles) {
        boolean owns = actorRoles.contains("TOUR_MANAGER") || actorRoles.contains("ADMIN")
                || (actorProfileId != null && (actorProfileId.equals(booking.getSchoolRepresentativeProfileId())
                        || actorProfileId.equals(booking.getSalesStaffProfileId())
                        || isSameSchool(actorProfileId, booking.getSchoolId())));
        if (!owns) {
            throw new AppException("BKG_ACCESS_DENIED", "You do not have access to this booking", HttpStatus.FORBIDDEN);
        }
    }

    private boolean isSameSchool(UUID actorProfileId, UUID bookingSchoolId) {
        if (actorProfileId == null || bookingSchoolId == null) {
            return false;
        }
        return schoolRepresentativeProfileRepository.findById(actorProfileId)
                .map(p -> p.getSchool() != null && bookingSchoolId.equals(p.getSchool().getId()))
                .orElse(false);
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
        List<BookingItineraryItem> items = version.getItineraryItems() != null
                ? version.getItineraryItems().stream()
                        .sorted(java.util.Comparator.comparing(
                                i -> i.getStartDatetime() != null ? i.getStartDatetime() : Instant.MIN))
                        .toList()
                : List.of();
        // Resolve activity + destination names in one batch (cross-context read into catalog).
        List<UUID> activityIds = items.stream()
                .map(BookingItineraryItem::getActivityId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, Activity> activitiesById = activityIds.isEmpty() ? Map.of()
                : activityRepository.findAllById(activityIds)
                        .stream().collect(Collectors.toMap(Activity::getId, a -> a));
        var school = version.getBooking() != null && version.getBooking().getSchoolRepresentativeProfileId() != null
                ? schoolRepresentativeProfileRepository.findById(version.getBooking().getSchoolRepresentativeProfileId())
                        .map(p -> p.getSchool())
                        .orElse(null)
                : null;
        List<BookingVersionResponse.ItineraryItem> itineraryItems = items.stream()
                .map(it -> {
                    Activity activity = it.getActivityId() == null ? null : activitiesById.get(it.getActivityId());
                    ActivityKind kind = it.getKind() != null ? it.getKind() : ActivityKind.NORMAL;
                    return new BookingVersionResponse.ItineraryItem(
                            kind,
                            it.getActivityId(),
                            activity != null ? activity.getName() : schoolSlotName(kind, school != null ? school.getName() : null),
                            activity != null && activity.getDestination() != null ? activity.getDestination().getId() : null,
                            activity != null && activity.getDestination() != null ? activity.getDestination().getName()
                                    : school != null ? school.getAddressLine() : null,
                            it.getStartDatetime(),
                            it.getTitle(),
                            it.getDescription(),
                            activity != null ? activity.getDetail() : null,
                            it.getPackageItineraryItemId(),
                            it.getOrigin());
                })
                .toList();
        List<BookingVersionResponse.VehicleLine> vehicles = version.getVehicles() != null
                ? version.getVehicles().stream()
                        .sorted(java.util.Comparator.comparingInt(BookingVersionVehicle::getSortOrder))
                        .map(v -> new BookingVersionResponse.VehicleLine(v.getVehicleType(), v.getQuantity(), v.getNote()))
                        .toList()
                : List.of();
        return new BookingVersionResponse(
                version.getId(),
                version.getBooking() != null ? version.getBooking().getId() : null,
                version.getVersionNo(),
                version.getStatus(),
                version.getNumberOfStudents(),
                version.getNumberOfTeachers(),
                version.getNumberOfParents(),
                version.getPricePerStudent(),
                ProposalMoney.nz(version.getPricePerTeacher()),
                ProposalMoney.nz(version.getPricePerParent()),
                version.expectedTotalAmount(),
                version.getDepositPercent(),
                version.getDepositAmount(),
                version.getOtherInfo(),
                vehicles,
                itineraryItems,
                version.getCreatedAt(),
                version.getUpdatedAt(),
                version.getDecisionSource(),
                version.getDecisionNote(),
                version.getDecidedAt(),
                isModifiedFromPackage(version));
    }

    private boolean isModifiedFromPackage(BookingVersion version) {
        Booking booking = version.getBooking();
        if (booking == null || booking.getTourPackageId() == null) {
            return false;
        }
        List<BookingItineraryItem> items = version.getItineraryItems() != null
                ? version.getItineraryItems()
                : List.of();
        boolean hasLineage = items.stream().anyMatch(item -> item.getOrigin() != null && !item.getOrigin().isBlank());
        if (!hasLineage) {
            // Legacy proposals predating package+delta — no origin metadata to compare.
            return false;
        }
        boolean hasAdded = items.stream()
                .anyMatch(item -> BookingItineraryItem.ORIGIN_ADDED.equals(item.getOrigin()));
        if (hasAdded) {
            return true;
        }
        Set<UUID> packageNormalIds = tourPackageItineraryItemRepository
                .findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(booking.getTourPackageId())
                .stream()
                .filter(item -> packageItemKind(item) == ActivityKind.NORMAL)
                .map(TourPackageItineraryItem::getId)
                .collect(Collectors.toSet());
        if (packageNormalIds.isEmpty()) {
            return false;
        }
        Set<UUID> keptPackageIds = items.stream()
                .filter(item -> BookingItineraryItem.ORIGIN_PACKAGE.equals(item.getOrigin()))
                .map(BookingItineraryItem::getPackageItineraryItemId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return !keptPackageIds.containsAll(packageNormalIds);
    }

    private String schoolSlotName(ActivityKind kind, String schoolName) {
        String suffix = schoolName != null && !schoolName.isBlank() ? " tại " + schoolName : " tại trường";
        if (kind == ActivityKind.PICKUP) {
            return "Đón học sinh" + suffix;
        }
        if (kind == ActivityKind.DROPOFF) {
            return "Trả học sinh" + suffix;
        }
        return null;
    }
}
