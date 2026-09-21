package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.BookingResponse;
import com.ventourkids.features.booking.dto.BookingStatusHistoryResponse;
import com.ventourkids.features.booking.dto.BookingTransferHistoryResponse;
import com.ventourkids.features.booking.dto.CreateBookingRequest;
import com.ventourkids.features.booking.dto.SalesStaffOptionResponse;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingTransferHistory;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.ProposalDecisionSource;
import com.ventourkids.features.booking.entity.BookingItineraryItem;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingTransferHistoryRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.identity.entity.AccountStatus;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.entity.SalesStaffProfile;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.identity.repository.SalesStaffProfileRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.identity.repository.TourOperatorStaffProfileRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class BookingServiceImpl implements BookingService {

    private final BookingRepository bookingRepository;
    private final BookingTransferHistoryRepository bookingTransferHistoryRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final BookingStateMachine bookingStateMachine;
    private final AuditLogRepository auditLogRepository;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final SalesStaffProfileRepository salesStaffProfileRepository;
    private final TourOperatorStaffProfileRepository tourOperatorStaffProfileRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final ActivityRepository activityRepository;
    private final TourPackageRepository tourPackageRepository;
    private final BookingAssignmentService bookingAssignmentService;
    private final ContractRepository contractRepository;

    public BookingServiceImpl(BookingRepository bookingRepository,
            BookingTransferHistoryRepository bookingTransferHistoryRepository,
            BookingVersionRepository bookingVersionRepository,
            BookingStateMachine bookingStateMachine,
            AuditLogRepository auditLogRepository,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            SalesStaffProfileRepository salesStaffProfileRepository,
            TourOperatorStaffProfileRepository tourOperatorStaffProfileRepository,
            OperationPlanRepository operationPlanRepository,
            ActivityRepository activityRepository,
            TourPackageRepository tourPackageRepository,
            BookingAssignmentService bookingAssignmentService,
            ContractRepository contractRepository) {
        this.bookingRepository = bookingRepository;
        this.bookingTransferHistoryRepository = bookingTransferHistoryRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.bookingStateMachine = bookingStateMachine;
        this.auditLogRepository = auditLogRepository;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.salesStaffProfileRepository = salesStaffProfileRepository;
        this.tourOperatorStaffProfileRepository = tourOperatorStaffProfileRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.activityRepository = activityRepository;
        this.tourPackageRepository = tourPackageRepository;
        this.bookingAssignmentService = bookingAssignmentService;
        this.contractRepository = contractRepository;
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

        validateTourPackage(req);

        Booking booking = new Booking();
        booking.setChannel(channel);
        booking.setTourPackageId(req.getTourPackageId());
        booking.setExpectedStudentCount(req.getExpectedStudentCount());
        booking.setExpectedTeacherCount(req.getExpectedTeacherCount());
        booking.setExpectedParentCount(req.getExpectedParentCount());
        booking.setTargetGrade(req.getTargetGrade());
        booking.setDesiredTourDate(req.getDesiredTourDate());
        booking.setSpecialRequirements(req.getSpecialRequirements());

        if ("SCHOOL_REPRESENTATIVE".equals(actorRole)) {
            booking.setSchoolRepresentativeProfileId(actorProfileId);
            // Booking ONLINE do Trường tạo: auto-assign ngay cho Sale rảnh nhất (ADR-ALT-ASSIGN)
            // rồi CLAIM → IN_CONSULTATION (đã nhận xử lý).
            booking.setSalesStaffProfileId(null);
        } else {
            // Sale tạo (ONLINE hộ / OFFLINE): sale tạo là sale sở hữu — không vào hàng đợi chung.
            booking.setSalesStaffProfileId(actorProfileId);
            booking.setSchoolRepresentativeProfileId(req.getSchoolRepresentativeProfileId());
            // Ghi nhận người tạo gốc cho booking OFFLINE (không thay đổi khi chuyển giao).
            if (channel == BookingChannel.OFFLINE) {
                booking.setCreatedBySalesProfileId(actorProfileId);
            }
        }

        // Seat+snapshot (ADR-BOOKING roster/op-plan + thảo luận 2026-07-12): booking mang school_id
        // (party — quan hệ pháp lý với TRƯỜNG); profile chỉ là actor/seat. Đây cũng là cột roster
        // dùng để authorize upload (RosterAuthorizationService) — thiếu nó school rep hợp lệ bị 403.
        // Null-safe: profile không resolve được thì để null (row cũ backfill bằng V32 reference).
        if (booking.getSchoolRepresentativeProfileId() != null) {
            schoolRepresentativeProfileRepository.findById(booking.getSchoolRepresentativeProfileId())
                    .map(p -> p.getSchool() != null ? p.getSchool().getId() : null)
                    .ifPresent(booking::setSchoolId);
        }

        Booking saved = bookingRepository.save(booking);
        bookingStateMachine.transition(saved, BookingTransitionEvent.SUBMIT, Set.of(actorRole), actorAccountId, null);
        Booking submitted = bookingRepository.save(saved);

        // ADR-ALT-ASSIGN: Booking ONLINE do Trường tạo — auto-assign + CLAIM ngay sau khi SUBMIT.
        if ("SCHOOL_REPRESENTATIVE".equals(actorRole)) {
            bookingAssignmentService.autoAssign(submitted);
            submitted = bookingRepository.save(submitted);
        }

        return toResponse(submitted);
    }

    private void validateTourPackage(CreateBookingRequest req) {
        if (req.getTourPackageId() == null) {
            return;
        }

        // Chỉ xác nhận gói PUBLISHED còn tồn tại. Không ép sĩ số theo min/maxCapacity
        // (giữ cột DB làm tham khảo; tránh hard-limit gây kẹt nghiệp vụ).
        tourPackageRepository
                .findByIdAndStatus(req.getTourPackageId(), TourPackageStatus.PUBLISHED)
                .orElseThrow(() -> new AppException("PKG_TOURPACKAGE_NOT_FOUND",
                        "Tour package not found or is not published", HttpStatus.NOT_FOUND));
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
        if (actorRoles.contains("TOUR_MANAGER")
                || actorRoles.contains("ADMIN")
                || actorRoles.contains("TOUR_OPERATOR_STAFF")) {
            // Operator staff share the cross-school roster matrix (RosterAuthorizationService) and
            // pick bookings on /students — BookingActorResolver does not resolve an operator
            // profileId, so this must not fall through to findById(null) on school-rep profiles.
            bookings = bookingRepository.findAll();
        } else if (actorRoles.contains("SALES_STAFF")) {
            List<Booking> queue = bookingRepository.findBySalesStaffProfileIdIsNullAndStatus(BookingStatus.PENDING);
            List<Booking> mine = bookingRepository.findBySalesStaffProfileId(actorProfileId);
            bookings = new ArrayList<>(queue.size() + mine.size());
            bookings.addAll(queue);
            bookings.addAll(mine);
        } else if (actorRoles.contains("SCHOOL_REPRESENTATIVE") && actorProfileId != null) {
            // Seat+snapshot: danh sách theo TRƯỜNG (mọi booking của trường, kể cả do seat cũ tạo) —
            // fallback theo profileId khi actor chưa resolve được trường hoặc booking cũ chưa backfill.
            UUID actorSchoolId = schoolRepresentativeProfileRepository.findById(actorProfileId)
                    .map(p -> p.getSchool() != null ? p.getSchool().getId() : null)
                    .orElse(null);
            bookings = actorSchoolId != null
                    ? bookingRepository.findBySchoolIdOrSchoolRepresentativeProfileId(actorSchoolId, actorProfileId)
                    : bookingRepository.findBySchoolRepresentativeProfileId(actorProfileId);
        } else {
            bookings = List.of();
        }
        return bookings.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public BookingResponse claim(UUID id, UUID salesProfileId, UUID actorAccountId) {
        Booking booking = getOrThrow(id);
        if (booking.getSalesStaffProfileId() != null) {
            throw new AppException("BKG_ALREADY_CLAIMED",
                    "This booking already has a sales owner", HttpStatus.CONFLICT);
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new AppException("BKG_INVALID_STATUS_TRANSITION",
                    "Only a PENDING unclaimed booking can be claimed", HttpStatus.CONFLICT);
        }
        booking.setSalesStaffProfileId(salesProfileId);
        try {
            bookingStateMachine.transition(booking, BookingTransitionEvent.CLAIM, Set.of("SALES_STAFF"), actorAccountId, null);
            return toResponse(bookingRepository.save(booking));
        } catch (org.springframework.orm.ObjectOptimisticLockingFailureException ex) {
            throw new AppException("BKG_ALREADY_CLAIMED",
                    "This booking already has a sales owner", HttpStatus.CONFLICT);
        }
    }

    @Override
    @Transactional
    public BookingResponse assign(UUID id, UUID salesStaffProfileId, Set<String> actorRoles, UUID actorAccountId) {
        if (!canAssignSales(actorRoles)) {
            throw new AppException("BKG_ACCESS_DENIED",
                    "Only Tour Manager or Admin may assign a booking to sales staff", HttpStatus.FORBIDDEN);
        }
        SalesStaffProfile sales = requireActiveSalesStaff(salesStaffProfileId);
        Booking booking = getOrThrow(id);
        if (booking.getSalesStaffProfileId() != null) {
            throw new AppException("BKG_ALREADY_CLAIMED",
                    "This booking already has a sales owner", HttpStatus.CONFLICT);
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new AppException("BKG_INVALID_STATUS_TRANSITION",
                    "Only a PENDING unclaimed booking can be assigned", HttpStatus.CONFLICT);
        }
        booking.setSalesStaffProfileId(sales.getId());
        try {
            bookingStateMachine.transition(booking, BookingTransitionEvent.CLAIM, actorRoles, actorAccountId, null);
            return toResponse(bookingRepository.save(booking));
        } catch (org.springframework.orm.ObjectOptimisticLockingFailureException ex) {
            throw new AppException("BKG_ALREADY_CLAIMED",
                    "This booking already has a sales owner", HttpStatus.CONFLICT);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<SalesStaffOptionResponse> listAssignableSalesStaff(Set<String> actorRoles) {
        if (!canAssignSales(actorRoles)) {
            throw new AppException("BKG_ACCESS_DENIED",
                    "Only Tour Manager or Admin may list assignable sales staff", HttpStatus.FORBIDDEN);
        }
        return salesStaffProfileRepository.findAllByAccountStatusOrderByName(AccountStatus.ACTIVE).stream()
                .map(sales -> {
                    String fullName = sales.getAccount() != null ? sales.getAccount().getFullName() : null;
                    String email = sales.getAccount() != null ? sales.getAccount().getEmail() : null;
                    return new SalesStaffOptionResponse(sales.getId(),
                            StringUtils.hasText(fullName) ? fullName : "Sales",
                            email);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SalesStaffOptionResponse> listAssignableOperators(Set<String> actorRoles) {
        if (!canAssignSales(actorRoles)) {
            throw new AppException("BKG_ACCESS_DENIED",
                    "Only Tour Manager or Admin may list assignable operators", HttpStatus.FORBIDDEN);
        }
        return tourOperatorStaffProfileRepository.findAllByAccountStatusOrderByName(AccountStatus.ACTIVE).stream()
                .map(operator -> {
                    String fullName = operator.getAccount() != null ? operator.getAccount().getFullName() : null;
                    String email = operator.getAccount() != null ? operator.getAccount().getEmail() : null;
                    return new SalesStaffOptionResponse(operator.getId(),
                            StringUtils.hasText(fullName) ? fullName : "Operator",
                            email);
                })
                .toList();
    }

    private static boolean canAssignSales(Set<String> actorRoles) {
        return actorRoles != null
                && (actorRoles.contains("TOUR_MANAGER") || actorRoles.contains("ADMIN"));
    }

    @Override
    @Transactional
    public BookingResponse reassign(UUID bookingId, UUID toSalesProfileId, UUID managerAccountId,
            String reason, Set<String> actorRoles) {
        if (!canAssignSales(actorRoles)) {
            throw new AppException("BKG_ACCESS_DENIED",
                    "Only Tour Manager or Admin may reassign a booking", HttpStatus.FORBIDDEN);
        }
        if (reason == null || reason.isBlank()) {
            throw new AppException("BKG_REASON_REQUIRED",
                    "A reason is required when reassigning a booking", HttpStatus.BAD_REQUEST);
        }
        Booking booking = getOrThrow(bookingId);
        requireSalesChangeAllowed(booking);
        bookingAssignmentService.managerReassign(booking, toSalesProfileId, managerAccountId, reason);
        return toResponse(bookingRepository.save(booking));
    }

    private void requireSalesChangeAllowed(Booking booking) {
        if (isSalesTransferLocked(booking)) {
            throw new AppException("BKG_SALES_LOCKED",
                    "Cannot change sales staff after the contract is signed or finalized",
                    HttpStatus.CONFLICT);
        }
    }

    private boolean isSalesTransferLocked(Booking booking) {
        return isSalesTransferLocked(booking,
                operationPlanRepository.findByBookingId(booking.getId()).orElse(null));
    }

    private boolean isSalesTransferLocked(Booking booking, OperationPlan operationPlan) {
        if (booking.getStatus() == BookingStatus.CANCELLED
                || booking.getStatus() == BookingStatus.COMPLETED
                || booking.getStatus() == BookingStatus.CONFIRMED
                || booking.getStatus() == BookingStatus.ONGOING) {
            return true;
        }
        if (operationPlan != null
                && (operationPlan.getStatus() == OperationPlanStatus.COMPLETED
                        || operationPlan.getStatus() == OperationPlanStatus.CANCELLED)) {
            return true;
        }
        return contractRepository.existsByBookingVersion_Booking_IdAndStatusIn(
                booking.getId(), List.of(ContractStatus.SIGNED, ContractStatus.TERMINATED))
                || contractRepository.existsByBookingVersion_Booking_IdAndRevenueRecognizedAtNotNull(booking.getId());
    }

    private SalesStaffProfile requireActiveSalesStaff(UUID salesStaffProfileId) {
        if (salesStaffProfileId == null) {
            throw new AppException("BKG_SALES_REQUIRED", "A sales staff profile is required", HttpStatus.BAD_REQUEST);
        }
        SalesStaffProfile sales = salesStaffProfileRepository.findById(salesStaffProfileId)
                .orElseThrow(() -> new AppException("BKG_SALES_NOT_FOUND",
                        "Sales staff not found", HttpStatus.NOT_FOUND));
        if (sales.getAccount() == null || sales.getAccount().getStatus() != AccountStatus.ACTIVE) {
            throw new AppException("BKG_SALES_INACTIVE",
                    "Sales staff account is not active", HttpStatus.CONFLICT);
        }
        return sales;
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
    public BookingResponse decline(UUID id, UUID salesProfileId, UUID actorAccountId, String reason) {
        Booking booking = getOrThrow(id);
        if (!salesProfileId.equals(booking.getSalesStaffProfileId())) {
            throw new AppException("BKG_ACCESS_DENIED", "You are not assigned to this booking", HttpStatus.FORBIDDEN);
        }
        if (reason == null || reason.isBlank()) {
            throw new AppException("BKG_REASON_REQUIRED",
                    "A reason is required when declining a booking", HttpStatus.BAD_REQUEST);
        }
        requireSalesChangeAllowed(booking);
        // ADR-ALT-ASSIGN: Sale từ chối → ghi nhận vào danh sách loại trừ, rồi auto-assign sang người tiếp theo.
        // Không giới hạn trạng thái PENDING — Sale có thể bận khi đang IN_CONSULTATION.
        bookingAssignmentService.reassignOnDecline(booking, salesProfileId, actorAccountId, reason.trim());
        return toResponse(bookingRepository.save(booking));
    }

    @Override
    @Transactional
    public BookingResponse cancel(UUID id, String reason, Set<String> actorRoles, UUID actorAccountId) {
        return cancelInternal(id, reason, null, null, actorRoles, actorAccountId, false);
    }

    @Override
    @Transactional
    public BookingResponse cancel(UUID id, String reason, String requestedBy, String requestChannel,
            Set<String> actorRoles, UUID actorAccountId) {
        return cancelInternal(id, reason, requestedBy, requestChannel, actorRoles, actorAccountId, true);
    }

    private BookingResponse cancelInternal(UUID id, String reason, String requestedBy, String requestChannel,
            Set<String> actorRoles, UUID actorAccountId, boolean apiRequest) {
        Booking booking = getOrThrow(id);
        // ADR-ALT-01: booking OFFLINE do sale sở hữu — school rep (kể cả sau khi trường onboard)
        // không được hủy trên portal; Sales / Tour Manager vẫn hủy được.
        if (booking.getChannel() == BookingChannel.OFFLINE
                && actorRoles.contains("SCHOOL_REPRESENTATIVE")
                && !actorRoles.contains("SALES_STAFF")
                && !actorRoles.contains("TOUR_MANAGER")
                && !actorRoles.contains("ADMIN")) {
            throw new AppException("BKG_CHANNEL_INVALID",
                    "OFFLINE bookings are managed by Sales — school cannot cancel via the portal",
                    HttpStatus.CONFLICT);
        }
        boolean staffCancellingOnBehalf = actorRoles.contains("SALES_STAFF") || actorRoles.contains("TOUR_MANAGER");
        if (apiRequest && staffCancellingOnBehalf
                && (!StringUtils.hasText(requestedBy) || !StringUtils.hasText(requestChannel))) {
            throw new AppException("BKG_CANCELLATION_REQUEST_REQUIRED",
                    "Sales/Tour Manager must record the school requester and request channel",
                    HttpStatus.BAD_REQUEST);
        }

        if (apiRequest && staffCancellingOnBehalf) {
            Map<String, Object> auditPayload = Map.of(
                    "cancelledOnBehalfOfSchool", true,
                    "requestedBy", requestedBy.trim(),
                    "requestChannel", requestChannel.trim());
            bookingStateMachine.transition(booking, BookingTransitionEvent.CANCEL, actorRoles, actorAccountId,
                    reason, auditPayload);
        } else {
            bookingStateMachine.transition(booking, BookingTransitionEvent.CANCEL, actorRoles, actorAccountId, reason);
        }
        return toResponse(bookingRepository.save(booking));
    }

    @Override
    public List<BookingStatusHistoryResponse> findHistory(UUID bookingId, UUID actorProfileId, Set<String> actorRoles) {
        Booking booking = getOrThrow(bookingId);
        assertOwnership(booking, actorProfileId, actorRoles);
        return auditLogRepository.findByDomainAndActionAndTargetIdOrderByCreatedAtAsc("BOOKING", "STATUS_CHANGE", bookingId).stream()
                .map(log -> new BookingStatusHistoryResponse(
                        log.getId(),
                        log.getFromStatus() != null ? BookingStatus.valueOf(log.getFromStatus()) : null,
                        log.getToStatus() != null ? BookingStatus.valueOf(log.getToStatus()) : null,
                        log.getActorAccountId(),
                        log.getReason(),
                        log.getCreatedAt(),
                        log.getPayload()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingTransferHistoryResponse> findTransferHistory(Set<String> actorRoles) {
        if (!canAssignSales(actorRoles)) {
            throw new AppException("BKG_ACCESS_DENIED",
                    "Only Tour Manager or Admin may view sales assignment history", HttpStatus.FORBIDDEN);
        }

        List<BookingTransferHistory> histories = bookingTransferHistoryRepository.findAllByOrderByCreatedAtDesc();
        Map<UUID, Booking> bookingsById = bookingRepository.findAllById(histories.stream()
                        .map(BookingTransferHistory::getBookingId)
                        .filter(java.util.Objects::nonNull)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Booking::getId, booking -> booking));
        Map<UUID, String> salesNames = salesStaffProfileRepository.findAllById(histories.stream()
                        .flatMap(history -> java.util.stream.Stream.of(
                                history.getFromSalesProfileId(),
                                history.getToSalesProfileId()))
                        .filter(java.util.Objects::nonNull)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(
                        SalesStaffProfile::getId,
                        sales -> sales.getAccount() != null && StringUtils.hasText(sales.getAccount().getFullName())
                                ? sales.getAccount().getFullName()
                                : "Sales"));

        return histories.stream()
                .map(history -> {
                    Booking booking = bookingsById.get(history.getBookingId());
                    return new BookingTransferHistoryResponse(
                            history.getId(),
                            history.getBookingId(),
                            booking != null ? computeDisplayName(booking) : null,
                            history.getFromSalesProfileId(),
                            salesNames.get(history.getFromSalesProfileId()),
                            history.getToSalesProfileId(),
                            salesNames.get(history.getToSalesProfileId()),
                            history.getAssignmentType(),
                            history.getTriggeredByAccountId(),
                            history.getReason(),
                            history.getCreatedAt());
                })
                .toList();
    }

    private Booking getOrThrow(UUID id) {
        return bookingRepository.findById(id)
                .orElseThrow(() -> new AppException("BKG_BOOKING_NOT_FOUND", "Booking not found", HttpStatus.NOT_FOUND));
    }

    /**
     * BR-49 — Sales Staff / School Rep may only access their own bookings; Tour Manager/Admin see all.
     * Sales may also open unclaimed PENDING bookings in the shared request queue in order to claim.
     */
    private void assertOwnership(Booking booking, UUID actorProfileId, Set<String> actorRoles) {
        if (actorRoles.contains("TOUR_MANAGER")
                || actorRoles.contains("ADMIN")
                || actorRoles.contains("TOUR_OPERATOR_STAFF")) {
            // Operator cần đọc booking summary trên workspace kế hoạch vận hành (trường, sĩ số, ngày đi).
            return;
        }
        boolean owns;
        if (actorRoles.contains("SALES_STAFF")) {
            boolean assignedToMe = actorProfileId != null && actorProfileId.equals(booking.getSalesStaffProfileId());
            boolean unclaimedQueue = booking.getSalesStaffProfileId() == null
                    && booking.getStatus() == BookingStatus.PENDING;
            owns = assignedToMe || unclaimedQueue;
        } else if (actorRoles.contains("SCHOOL_REPRESENTATIVE")) {
            // Seat+snapshot: quyền là CỦA TRƯỜNG, không của cá nhân seat — trường bàn giao người đại
            // diện thì seat mới vẫn phải mở được booking cũ của trường mình. So profileId trước
            // (nhanh, khớp đa số), fallback so school_id (booking cũ chưa backfill school_id → false).
            owns = actorProfileId != null && (actorProfileId.equals(booking.getSchoolRepresentativeProfileId())
                    || isSameSchool(actorProfileId, booking.getSchoolId()));
        } else {
            // Role không liên quan đến booking (PARENT, TEACHER, TOUR_OPERATOR_STAFF...) — actorProfileId
            // không được BookingActorResolver resolve nên luôn null; từ chối thẳng thay vì NPE.
            owns = false;
        }
        if (!owns) {
            throw new AppException("BKG_ACCESS_DENIED", "You do not have access to this booking", HttpStatus.FORBIDDEN);
        }
    }

    /** Actor (school rep) có thuộc đúng trường của booking không — null-safe cả hai phía. */
    private boolean isSameSchool(UUID actorProfileId, UUID bookingSchoolId) {
        if (bookingSchoolId == null) {
            return false;
        }
        return schoolRepresentativeProfileRepository.findById(actorProfileId)
                .map(p -> p.getSchool() != null && bookingSchoolId.equals(p.getSchool().getId()))
                .orElse(false);
    }

    private BookingResponse toResponse(Booking booking) {
        // Người liên hệ (seat) + trường (party) — sale cần xem đủ khi mở booking. Chạy trong
        // read transaction (School/Account lazy). Snapshot người đứng tên NẰM ở booking_versions;
        // ở đây trả thông tin SỐNG hiện tại của trường/người liên hệ để làm việc.
        var profile = booking.getSchoolRepresentativeProfileId() == null ? null
                : schoolRepresentativeProfileRepository.findById(booking.getSchoolRepresentativeProfileId()).orElse(null);
        var school = profile != null ? profile.getSchool() : null;

        String salesStaffName = booking.getSalesStaffProfileId() == null ? null
                : salesStaffProfileRepository.findById(booking.getSalesStaffProfileId())
                        .map(s -> s.getAccount() != null ? s.getAccount().getFullName() : null)
                        .orElse(null);

        var operationPlan = operationPlanRepository.findByBookingId(booking.getId()).orElse(null);
        UUID operationPlanId = operationPlan != null ? operationPlan.getId() : null;
        UUID operatorStaffProfileId = operationPlan != null ? operationPlan.getLeadOperatorStaffProfileId() : null;
        String operatorStaffName = operatorStaffProfileId == null ? null
                : tourOperatorStaffProfileRepository.findById(operatorStaffProfileId)
                        .map(operator -> operator.getAccount() != null ? operator.getAccount().getFullName() : null)
                        .orElse(null);
        String operationPlanStatus = operationPlan != null && operationPlan.getStatus() != null
                ? operationPlan.getStatus().name()
                : null;
        Instant schoolRosterConfirmedAt = operationPlan != null
                ? operationPlan.getSchoolRosterConfirmedAt()
                : null;

        return new BookingResponse(
                booking.getId(),
                computeDisplayName(booking),
                booking.getStatus(),
                booking.getChannel(),
                booking.getTourPackageId(),
                booking.getSchoolRepresentativeProfileId(),
                booking.getSalesStaffProfileId(),
                school != null ? school.getId() : booking.getSchoolId(),
                school != null ? school.getName() : null,
                school != null ? school.getAddressLine() : null,
                school != null ? school.getPhone() : null,
                school != null ? school.getEmail() : null,
                profile != null ? profile.getFullName() : null,
                profile != null ? profile.getPositionTitle() : null,
                profile != null ? profile.getContactPhone() : null,
                profile != null ? profile.getContactEmail() : null,
                profile != null && profile.getAccount() != null,
                salesStaffName,
                operationPlanId,
                operatorStaffProfileId,
                operatorStaffName,
                operationPlanStatus,
                schoolRosterConfirmedAt,
                null,
                school != null ? "Đón học sinh tại " + school.getName() : "Đón học sinh tại trường",
                null,
                school != null ? "Trả học sinh tại " + school.getName() : "Trả học sinh tại trường",
                booking.getExpectedStudentCount(),
                booking.getExpectedTeacherCount(),
                booking.getExpectedParentCount(),
                booking.getTargetGrade(),
                booking.getDesiredTourDate(),
                booking.getSpecialRequirements(),
                booking.getCreatedAt(),
                booking.getUpdatedAt(),
                isSalesTransferLocked(booking, operationPlan));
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

        String destinations = latestProposalDestinations(booking.getId(), schoolName);

        if (schoolName != null && destinations != null) {
            return schoolName + " · " + destinations;
        }
        if (schoolName != null) {
            return schoolName;
        }
        return destinations; // may be null — FE shows a placeholder
    }

    /**
     * Up to 2 distinct destination names from the newest booking version's itinerary activities.
     * Bỏ qua điểm đến trùng tên trường (vd hoạt động "đón/trả HS tại trường" lấy điểm đến = trường)
     * để tên nhận diện không lặp "Trường X · Trường X, ...".
     */
    private String latestProposalDestinations(UUID bookingId, String schoolName) {
        BookingVersion latest = bookingVersionRepository.findByBooking_IdOrderByVersionNoDesc(bookingId).stream()
                .findFirst().orElse(null);
        if (latest == null) {
            return null;
        }
        List<BookingItineraryItem> items = latest.getItineraryItems() != null
                ? latest.getItineraryItems()
                : List.of();
        if (items.isEmpty()) {
            return null;
        }
        Map<UUID, Activity> byId = activityRepository
                .findAllById(items.stream()
                        .map(BookingItineraryItem::getActivityId)
                        .filter(java.util.Objects::nonNull)
                        .toList())
                .stream().collect(Collectors.toMap(Activity::getId, a -> a));
        String normalizedSchool = schoolName == null ? null : schoolName.trim().toLowerCase();
        Set<String> names = new LinkedHashSet<>();
        for (BookingItineraryItem item : items) {
            Activity activity = byId.get(item.getActivityId());
            if (activity != null && activity.getDestination() != null) {
                String destName = activity.getDestination().getName();
                // Bỏ điểm đến chính là trường (đón/trả HS) để không lặp với tên trường ở đầu.
                boolean sameAsSchool = normalizedSchool != null && destName != null
                        && (destName.trim().toLowerCase().contains(normalizedSchool)
                                || normalizedSchool.contains(destName.trim().toLowerCase()));
                if (!sameAsSchool) {
                    names.add(destName);
                }
            }
            if (names.size() >= 2) {
                break;
            }
        }
        return names.isEmpty() ? null : String.join(", ", names);
    }
}
