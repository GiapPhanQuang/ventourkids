package com.ventourkids.features.booking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.ExecuteTourCancellationRequest;
import com.ventourkids.features.booking.dto.RejectTourCancellationRequest;
import com.ventourkids.features.booking.dto.RequestTourCancellationRequest;
import com.ventourkids.features.booking.dto.TourCancellationQuoteResponse;
import com.ventourkids.features.booking.dto.TourCancellationResponse;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.entity.TourCancellation;
import com.ventourkids.features.booking.entity.TourCancellationGrounds;
import com.ventourkids.features.booking.entity.TourCancellationPolicyBand;
import com.ventourkids.features.booking.entity.TourCancellationStatus;
import com.ventourkids.features.booking.event.TourCancellationLifecycleEvent;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.booking.repository.TourCancellationRepository;
import com.ventourkids.management.admin.service.SystemPolicyJsonService;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class TourCancellationService {

    public static final String POLICY_CODE = "TOUR_CANCELLATION";
    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Set<BookingStatus> CANCELLABLE =
            Set.of(BookingStatus.ACCEPTED, BookingStatus.CONFIRMED);

    private final BookingRepository bookingRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final ContractRepository contractRepository;
    private final TourCancellationRepository tourCancellationRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final OperationPlanService operationPlanService;
    private final BookingStateMachine bookingStateMachine;
    private final SystemPolicyJsonService systemPolicyJsonService;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    public TourCancellationService(
            BookingRepository bookingRepository,
            BookingVersionRepository bookingVersionRepository,
            ContractRepository contractRepository,
            TourCancellationRepository tourCancellationRepository,
            OperationPlanRepository operationPlanRepository,
            OperationPlanService operationPlanService,
            BookingStateMachine bookingStateMachine,
            SystemPolicyJsonService systemPolicyJsonService,
            ObjectMapper objectMapper,
            ApplicationEventPublisher eventPublisher) {
        this.bookingRepository = bookingRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.contractRepository = contractRepository;
        this.tourCancellationRepository = tourCancellationRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.operationPlanService = operationPlanService;
        this.bookingStateMachine = bookingStateMachine;
        this.systemPolicyJsonService = systemPolicyJsonService;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public TourCancellationQuoteResponse quote(
            UUID bookingId, TourCancellationGrounds grounds, BigDecimal amountPaidOverride,
            BigDecimal fixedFee, BigDecimal nonRefundableCost) {
        Booking booking = getBooking(bookingId);
        assertCancellableStatus(booking);
        MoneyContext money = resolveMoney(booking, amountPaidOverride);
        int days = daysUntilTour(booking);
        TourCancellationGrounds effectiveGrounds =
                grounds != null ? grounds : TourCancellationGrounds.SCHOOL;
        TourCancellationPolicyCalculator.Quote quote = TourCancellationPolicyCalculator.quote(
                effectiveGrounds, days, money.deposit(), money.paid(),
                nz(fixedFee), nz(nonRefundableCost));
        boolean hasOpen = tourCancellationRepository.existsByBookingIdAndStatus(
                bookingId, TourCancellationStatus.REQUESTED);
        return new TourCancellationQuoteResponse(
                bookingId,
                booking.getDesiredTourDate(),
                days,
                effectiveGrounds,
                quote.band(),
                quote.description(),
                money.deposit(),
                money.paid(),
                nz(fixedFee),
                nz(nonRefundableCost),
                quote.suggestedRefund(),
                quote.retainedAmount(),
                money.contract() != null ? money.contract().getId() : null,
                hasOpen);
    }

    @Transactional
    public TourCancellationResponse request(
            UUID bookingId, RequestTourCancellationRequest req, UUID actorAccountId, Set<String> roles) {
        Booking booking = getBooking(bookingId);
        assertCancellableStatus(booking);
        assertCanRequest(booking, roles);
        if (tourCancellationRepository.existsByBookingIdAndStatus(bookingId, TourCancellationStatus.EXECUTED)) {
            throw new AppException("BKG_TOUR_ALREADY_CANCELLED",
                    "This booking already has an executed tour cancellation", HttpStatus.CONFLICT);
        }
        if (tourCancellationRepository.existsByBookingIdAndStatus(bookingId, TourCancellationStatus.REQUESTED)) {
            throw new AppException("BKG_TOUR_CANCEL_REQUEST_EXISTS",
                    "An open tour-cancellation request already exists for this booking", HttpStatus.CONFLICT);
        }
        boolean salesOnBehalf = roles.contains("SALES_STAFF") || roles.contains("TOUR_MANAGER")
                || roles.contains("ADMIN");
        if (salesOnBehalf && (!StringUtils.hasText(req.requestedBy()) || !StringUtils.hasText(req.requestChannel()))) {
            throw new AppException("BKG_CANCELLATION_REQUEST_REQUIRED",
                    "Sales/Tour Manager must record the school requester and request channel",
                    HttpStatus.BAD_REQUEST);
        }

        TourCancellationGrounds grounds =
                req.grounds() != null ? req.grounds() : TourCancellationGrounds.SCHOOL;
        MoneyContext money = resolveMoney(booking, null);
        int days = daysUntilTour(booking);
        TourCancellationPolicyCalculator.Quote quote = TourCancellationPolicyCalculator.quote(
                grounds, days, money.deposit(), money.paid(), BigDecimal.ZERO, BigDecimal.ZERO);

        TourCancellation row = new TourCancellation();
        row.setBookingId(bookingId);
        row.setOperationPlanId(operationPlanRepository.findByBookingId(bookingId)
                .map(OperationPlan::getId).orElse(null));
        row.setContractId(money.contract() != null ? money.contract().getId() : null);
        row.setStatus(TourCancellationStatus.REQUESTED);
        row.setGrounds(grounds);
        row.setDaysUntilTour(days);
        row.setPolicyBand(quote.band());
        row.setPolicySnapshot(loadPolicySnapshot(money.contract()));
        row.setDepositAmount(money.deposit());
        row.setAmountPaid(money.paid());
        row.setSuggestedRefund(quote.suggestedRefund());
        row.setReason(req.reason().trim());
        row.setRequestedBy(StringUtils.hasText(req.requestedBy()) ? req.requestedBy().trim() : null);
        row.setRequestChannel(StringUtils.hasText(req.requestChannel()) ? req.requestChannel().trim() : null);
        row.setRequestedByAccountId(actorAccountId);
        TourCancellation saved = tourCancellationRepository.save(row);
        eventPublisher.publishEvent(new TourCancellationLifecycleEvent(
                saved.getId(),
                bookingId,
                TourCancellationStatus.REQUESTED,
                actorAccountId,
                saved.getReason(),
                saved.getSuggestedRefund(),
                Instant.now()));
        return toResponse(saved, quote.description());
    }

    @Transactional
    public TourCancellationResponse reject(
            UUID bookingId, RejectTourCancellationRequest req, UUID actorAccountId, Set<String> roles) {
        assertManager(roles);
        TourCancellation row = tourCancellationRepository
                .findByBookingIdAndStatus(bookingId, TourCancellationStatus.REQUESTED)
                .orElseThrow(() -> new AppException("BKG_TOUR_CANCEL_REQUEST_NOT_FOUND",
                        "No open tour-cancellation request for this booking", HttpStatus.NOT_FOUND));
        row.setStatus(TourCancellationStatus.REJECTED);
        row.setRejectedByAccountId(actorAccountId);
        row.setRejectedAt(Instant.now());
        row.setRejectionReason(req.rejectionReason().trim());
        TourCancellation saved = tourCancellationRepository.save(row);
        eventPublisher.publishEvent(new TourCancellationLifecycleEvent(
                saved.getId(),
                bookingId,
                TourCancellationStatus.REJECTED,
                actorAccountId,
                saved.getRejectionReason(),
                saved.getSuggestedRefund(),
                Instant.now()));
        return toResponse(saved, null);
    }

    @Transactional
    public TourCancellationResponse execute(
            UUID bookingId, ExecuteTourCancellationRequest req, UUID actorAccountId, Set<String> roles) {
        assertManager(roles);
        Booking booking = getBooking(bookingId);
        assertCancellableStatus(booking);

        Optional<OperationPlan> planOpt = operationPlanRepository.findByBookingId(bookingId);
        if (planOpt.isPresent()) {
            OperationPlanStatus planStatus = planOpt.get().getStatus();
            if (planStatus == OperationPlanStatus.IN_PROGRESS || planStatus == OperationPlanStatus.COMPLETED) {
                throw new AppException("BKG_TOUR_CANCEL_PLAN_IN_PROGRESS",
                        "Cannot cancel a tour whose operation plan is already in progress or completed",
                        HttpStatus.CONFLICT);
            }
        }

        if (tourCancellationRepository.existsByBookingIdAndStatus(bookingId, TourCancellationStatus.EXECUTED)) {
            throw new AppException("BKG_TOUR_ALREADY_CANCELLED",
                    "This booking already has an executed tour cancellation", HttpStatus.CONFLICT);
        }

        TourCancellationGrounds grounds = req.grounds();
        MoneyContext money = resolveMoney(booking, req.amountPaid());
        int days = daysUntilTour(booking);
        BigDecimal fixedFee = nz(req.fixedFee());
        BigDecimal nonRefundable = nz(req.nonRefundableCost());
        TourCancellationPolicyCalculator.Quote quote = TourCancellationPolicyCalculator.quote(
                grounds, days, money.deposit(), money.paid(), fixedFee, nonRefundable);

        BigDecimal actualRefund = req.actualRefund() != null ? nz(req.actualRefund()) : quote.suggestedRefund();
        if (actualRefund.compareTo(quote.suggestedRefund()) != 0 && !StringUtils.hasText(req.overrideNote())) {
            throw new AppException("BKG_TOUR_CANCEL_OVERRIDE_NOTE_REQUIRED",
                    "Override note is required when actual refund differs from suggested amount",
                    HttpStatus.BAD_REQUEST);
        }
        if (!StringUtils.hasText(req.reason())) {
            throw new AppException("BKG_TOUR_CANCEL_REASON_REQUIRED",
                    "Cancellation reason is required", HttpStatus.BAD_REQUEST);
        }

        Optional<TourCancellation> openRequest = tourCancellationRepository
                .findByBookingIdAndStatus(bookingId, TourCancellationStatus.REQUESTED);
        TourCancellation row = openRequest.orElseGet(TourCancellation::new);
        if (row.getId() == null) {
            row.setBookingId(bookingId);
            row.setRequestedByAccountId(actorAccountId);
        }
        row.setOperationPlanId(planOpt.map(OperationPlan::getId).orElse(null));
        row.setContractId(money.contract() != null ? money.contract().getId() : null);
        row.setGrounds(grounds);
        row.setDaysUntilTour(days);
        row.setPolicyBand(quote.band());
        row.setPolicySnapshot(loadPolicySnapshot(money.contract()));
        row.setDepositAmount(money.deposit());
        row.setAmountPaid(money.paid());
        row.setFixedFee(fixedFee);
        row.setNonRefundableCost(nonRefundable);
        row.setSuggestedRefund(quote.suggestedRefund());
        row.setActualRefund(actualRefund);
        final String reason = StringUtils.hasText(req.overrideNote())
                ? req.reason().trim() + " | override: " + req.overrideNote().trim()
                : req.reason().trim();
        row.setReason(reason);
        if (StringUtils.hasText(req.requestedBy())) {
            row.setRequestedBy(req.requestedBy().trim());
        }
        if (StringUtils.hasText(req.requestChannel())) {
            row.setRequestChannel(req.requestChannel().trim());
        }

        Map<String, Object> audit = new java.util.LinkedHashMap<>();
        audit.put("tourCancelled", true);
        audit.put("grounds", grounds.name());
        audit.put("policyBand", quote.band().name());
        audit.put("daysUntilTour", days);
        audit.put("suggestedRefund", quote.suggestedRefund());
        audit.put("actualRefund", actualRefund);
        BigDecimal retained = money.paid().subtract(actualRefund).max(BigDecimal.ZERO);
        audit.put("retainedAmount", retained);
        if (StringUtils.hasText(req.overrideNote())) {
            audit.put("overrideNote", req.overrideNote().trim());
        }

        bookingStateMachine.transition(
                booking,
                BookingTransitionEvent.TOUR_CANCELLED,
                roles,
                actorAccountId,
                reason,
                audit);
        bookingRepository.save(booking);

        planOpt.ifPresent(plan -> operationPlanService.cancel(
                plan.getId(), actorAccountId, true, reason));

        // Keep revenue_recognized_at + confirmed_total for audit; analytics excludes TERMINATED from tour revenue.
        if (money.contract() != null && money.contract().getStatus() == ContractStatus.SIGNED) {
            money.contract().setStatus(ContractStatus.TERMINATED);
            contractRepository.save(money.contract());
        }

        row.setStatus(TourCancellationStatus.EXECUTED);
        row.setExecutedByAccountId(actorAccountId);
        row.setExecutedAt(Instant.now());
        // amountPaid + actualRefund remain the source for cancellation income (retained = paid − refund).
        return toResponse(tourCancellationRepository.save(row), quote.description());
    }

    @Transactional(readOnly = true)
    public List<TourCancellationResponse> listForBooking(UUID bookingId) {
        return tourCancellationRepository.findByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                .map(row -> toResponse(row, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TourCancellationResponse> listOpenRequests() {
        return tourCancellationRepository.findByStatusOrderByCreatedAtDesc(TourCancellationStatus.REQUESTED)
                .stream()
                .map(row -> toResponse(row, null))
                .toList();
    }

    /** Used at contract finalize to freeze live policy onto the contract row. */
    public JsonNode currentPolicySnapshot() {
        return loadPolicySnapshot(null);
    }

    private void assertManager(Set<String> roles) {
        if (!roles.contains("TOUR_MANAGER") && !roles.contains("ADMIN")) {
            throw new AppException("BKG_ACCESS_DENIED",
                    "Only Tour Manager or Admin may execute or reject tour cancellation",
                    HttpStatus.FORBIDDEN);
        }
    }

    private void assertCanRequest(Booking booking, Set<String> roles) {
        boolean school = roles.contains("SCHOOL_REPRESENTATIVE");
        boolean staff = roles.contains("SALES_STAFF") || roles.contains("TOUR_MANAGER")
                || roles.contains("ADMIN");
        if (!school && !staff) {
            throw new AppException("BKG_ACCESS_DENIED",
                    "Not allowed to request tour cancellation", HttpStatus.FORBIDDEN);
        }
        if (school && booking.getChannel() == BookingChannel.OFFLINE
                && !staff) {
            throw new AppException("BKG_CHANNEL_INVALID",
                    "OFFLINE bookings are managed by Sales — school cannot request cancel via the portal",
                    HttpStatus.CONFLICT);
        }
    }

    private void assertCancellableStatus(Booking booking) {
        if (!CANCELLABLE.contains(booking.getStatus())) {
            throw new AppException("BKG_TOUR_CANCEL_INVALID_STATUS",
                    "Late tour cancellation is only allowed for ACCEPTED or CONFIRMED bookings",
                    HttpStatus.CONFLICT);
        }
    }

    private Booking getBooking(UUID bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException("BKG_BOOKING_NOT_FOUND",
                        "Booking not found", HttpStatus.NOT_FOUND));
    }

    private int daysUntilTour(Booking booking) {
        LocalDate today = LocalDate.now(ZONE_VN);
        LocalDate tourDate = booking.getDesiredTourDate();
        long days = ChronoUnit.DAYS.between(today, tourDate);
        return (int) days;
    }

    private record MoneyContext(BigDecimal deposit, BigDecimal paid, Contract contract) {
    }

    private MoneyContext resolveMoney(Booking booking, BigDecimal amountPaidOverride) {
        Optional<BookingVersion> accepted = bookingVersionRepository
                .findByBooking_IdAndStatus(booking.getId(), BookingVersionStatus.ACCEPTED);
        Contract contract = accepted
                .flatMap(v -> contractRepository.findByBookingVersion_Id(v.getId()).stream()
                        .filter(c -> c.getStatus() == ContractStatus.SIGNED
                                || c.getStatus() == ContractStatus.TERMINATED
                                || c.getStatus() == ContractStatus.APPROVED_FOR_SIGNING)
                        .findFirst())
                .orElse(null);

        BigDecimal deposit = BigDecimal.ZERO;
        if (contract != null && contract.getConfirmedDepositAmount() != null) {
            deposit = contract.getConfirmedDepositAmount();
        } else if (accepted.isPresent() && accepted.get().getDepositAmount() != null) {
            deposit = accepted.get().getDepositAmount();
        }

        BigDecimal paid = amountPaidOverride != null
                ? nz(amountPaidOverride)
                : (contract != null && contract.getConfirmedDepositAmount() != null
                        ? contract.getConfirmedDepositAmount()
                        : deposit);
        return new MoneyContext(nz(deposit), nz(paid), contract);
    }

    private JsonNode loadPolicySnapshot(Contract contract) {
        if (contract != null && contract.getCancellationPolicySnapshot() != null) {
            return contract.getCancellationPolicySnapshot().deepCopy();
        }
        return systemPolicyJsonService.findByCode(POLICY_CODE)
                .map(p -> p.getValueJsonb() != null ? p.getValueJsonb().deepCopy() : emptyPolicy())
                .orElseGet(this::defaultPolicyNode);
    }

    private JsonNode emptyPolicy() {
        return objectMapper.createObjectNode();
    }

    private JsonNode defaultPolicyNode() {
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode bands = root.putObject("bands");
        bands.putObject("gte14").put("minDays", 14).put("keepDepositPercent", 0);
        bands.putObject("d7_13").put("minDays", 7).put("maxDays", 13).put("keepDepositPercent", 50);
        bands.putObject("d3_6").put("minDays", 3).put("maxDays", 6).put("keepDepositPercent", 100);
        bands.putObject("lt3").put("maxDays", 2).put("keepDepositPercent", 100).put("noRefund", true);
        root.put("operatorFaultFullRefund", true);
        root.put("forceMajeureFullRefund", true);
        return root;
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private TourCancellationResponse toResponse(TourCancellation row, String bandDescription) {
        String description = bandDescription;
        if (description == null && row.getPolicyBand() != null) {
            description = switch (row.getPolicyBand()) {
                case GTE14 -> "Hoàn 100% đã thu trừ phí cố định";
                case D7_13 -> "Giữ 50% cọc";
                case D3_6 -> "Giữ 100% cọc";
                case LT3 -> "Không hoàn";
                case FULL_REFUND -> "Hoàn số đã thu trừ chi phí bắt buộc không hoàn";
            };
        }
        return new TourCancellationResponse(
                row.getId(),
                row.getBookingId(),
                row.getOperationPlanId(),
                row.getContractId(),
                row.getStatus(),
                row.getGrounds(),
                row.getDaysUntilTour(),
                row.getPolicyBand(),
                description,
                row.getDepositAmount(),
                row.getAmountPaid(),
                row.getFixedFee(),
                row.getNonRefundableCost(),
                row.getSuggestedRefund(),
                row.getActualRefund(),
                row.getReason(),
                row.getRequestedBy(),
                row.getRequestChannel(),
                row.getExecutedAt(),
                row.getRejectedAt(),
                row.getRejectionReason(),
                row.getCreatedAt());
    }
}
