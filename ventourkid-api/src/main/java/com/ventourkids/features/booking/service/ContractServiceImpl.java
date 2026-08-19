package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.ConfirmContractAmountsRequest;
import com.ventourkids.features.booking.dto.ContractResponse;
import com.ventourkids.features.booking.dto.ContractRevenueItemResponse;
import com.ventourkids.features.booking.dto.UpdateContractClausesRequest;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractClauseSnapshot;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.entity.ContractTemplate;
import com.ventourkids.features.booking.entity.ContractTemplateClause;
import com.ventourkids.features.booking.entity.ProposalDecisionSource;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.booking.repository.ContractTemplateRepository;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Vòng đời hợp đồng (rút gọn): tạo shell → đính bản scan đã ký → finalize.
 * Đường chuẩn hiện tại không còn sinh từ template / duyệt nội dung TM.
 * API legacy (submitReview / approve / reject / template) vẫn giữ để tương thích dữ liệu cũ.
 */
@Service
public class ContractServiceImpl implements ContractService {

    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024; // 10MB, BR-61
    /** Trạng thái "đang sống" — chặn tạo contract thứ 2 cho cùng version (ADR-04 §4). Gồm cả legacy. */
    private static final List<ContractStatus> ACTIVE_STATUSES = List.of(
            ContractStatus.DRAFT, ContractStatus.PENDING_REVIEW, ContractStatus.APPROVED_FOR_SIGNING,
            ContractStatus.SIGNED, ContractStatus.SUBMITTED, ContractStatus.APPROVED);

    private final BookingVersionRepository bookingVersionRepository;
    private final ContractRepository contractRepository;
    private final ContractTemplateRepository contractTemplateRepository;
    private final BookingRepository bookingRepository;
    private final ContractStorageService contractStorageService;
    private final BookingStateMachine bookingStateMachine;
    private final OperationPlanService operationPlanService;
    private final ContractTemplateService contractTemplateService;
    private final ContractExportService contractExportService;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final ContractAmountOcrService contractAmountOcrService;
    /** Ngưỡng tổng giá trị bắt buộc TM duyệt (BR-ALT-06) — mặc định 100 triệu, chờ stakeholder chốt. */
    private final BigDecimal reviewThreshold;

    public ContractServiceImpl(BookingVersionRepository bookingVersionRepository,
            ContractRepository contractRepository,
            ContractTemplateRepository contractTemplateRepository,
            BookingRepository bookingRepository,
            ContractStorageService contractStorageService,
            BookingStateMachine bookingStateMachine,
            OperationPlanService operationPlanService,
            ContractTemplateService contractTemplateService,
            ContractExportService contractExportService,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            ContractAmountOcrService contractAmountOcrService,
            @Value("${booking.contract.review-threshold:100000000}") BigDecimal reviewThreshold) {
        this.bookingVersionRepository = bookingVersionRepository;
        this.contractRepository = contractRepository;
        this.contractTemplateRepository = contractTemplateRepository;
        this.bookingRepository = bookingRepository;
        this.contractStorageService = contractStorageService;
        this.operationPlanService = operationPlanService;
        this.bookingStateMachine = bookingStateMachine;
        this.contractTemplateService = contractTemplateService;
        this.contractExportService = contractExportService;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.contractAmountOcrService = contractAmountOcrService;
        this.reviewThreshold = reviewThreshold;
    }

    @Override
    @Transactional
    public ContractResponse createDraft(UUID bookingVersionId, UUID contractTemplateId, String content,
            UUID salesProfileId, UUID actorAccountId) {
        BookingVersion version = bookingVersionRepository.findById(bookingVersionId)
                .orElseThrow(() -> new AppException("BKG_VERSION_NOT_FOUND", "Booking version not found",
                        HttpStatus.NOT_FOUND));

        // ADR-04 §4
        if (contractRepository.existsByBookingVersion_IdAndStatusIn(bookingVersionId, ACTIVE_STATUSES)) {
            throw new AppException("BKG_CONTRACT_ALREADY_ACTIVE",
                    "An active contract already exists for this booking version", HttpStatus.CONFLICT);
        }

        Contract contract = new Contract();
        contract.setBookingVersion(version);

        if (content != null && !content.isBlank()) {
            // Legacy: hợp đồng tự soạn chữ — vẫn DRAFT (cần submitReview nếu dùng API cũ).
            contract.setStatus(ContractStatus.DRAFT);
            contract.setContent(content);
        } else {
            // The normal path snapshots the newest ACTIVE template. An explicit ID
            // remains available when Sales deliberately selects an active version.
            ContractTemplate template = contractTemplateId != null
                    ? contractTemplateRepository.findById(contractTemplateId)
                            .orElseThrow(() -> new AppException("BKG_TEMPLATE_NOT_FOUND",
                                    "Contract template not found", HttpStatus.NOT_FOUND))
                    : contractTemplateService.getActiveTemplateOrThrow();
            if (template.getStatus() != com.ventourkids.features.booking.entity.ContractTemplateStatus.ACTIVE) {
                throw new AppException("BKG_TEMPLATE_NOT_ACTIVE",
                        "Only an ACTIVE contract template can be used", HttpStatus.CONFLICT);
            }
            List<ContractClauseSnapshot> clauses = contractTemplateService.snapshotClauses(template);
            Map<String, String> variables = contractTemplateService.resolveVariables(version);
            contract.setStatus(ContractStatus.DRAFT);
            contract.setContractTemplate(template);
            contract.setTemplateVersion(template.getVersion());
            contract.setClauses(clauses);
            contract.setVariables(variables);
            contract.setContent(template.getContent() != null && !template.getContent().isBlank()
                    ? contractTemplateService.renderHtml(template.getContent(), variables)
                    : contractTemplateService.renderPlainText(clauses, variables));
        }

        return toResponse(contractRepository.save(contract));
    }

    /**
     * Routing duyệt có điều kiện (ADR-ALT-02 Option 2C): khớp template + dưới ngưỡng + kênh ONLINE
     * → auto APPROVED_FOR_SIGNING; ngược lại → PENDING_REVIEW chờ Tour Manager.
     */
    @Override
    @Transactional
    public ContractResponse submitReview(UUID contractId, UUID salesProfileId, UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);
        if (contract.getStatus() != ContractStatus.DRAFT) {
            throw new AppException("BKG_CONTRACT_NOT_DRAFT",
                    "Only a DRAFT contract can be submitted for review", HttpStatus.CONFLICT);
        }

        Booking booking = contract.getBookingVersion().getBooking();
        boolean needsReview = !computeDeviatedIndexes(contract).isEmpty()
                || totalValue(contract.getBookingVersion()).compareTo(reviewThreshold) > 0
                || booking.getChannel() == BookingChannel.OFFLINE;

        contract.setSubmittedAt(Instant.now());
        contract.setStatus(needsReview ? ContractStatus.PENDING_REVIEW : ContractStatus.APPROVED_FOR_SIGNING);
        return toResponse(contractRepository.save(contract));
    }

    @Override
    @Transactional
    public ContractResponse attachSignedFile(UUID contractId, MultipartFile file, UUID actorProfileId,
            Set<String> actorRoles, UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);
        assertCanAccessContract(contract, actorProfileId, actorRoles);

        // BR-61
        boolean isPdf = "application/pdf".equals(file.getContentType());
        if (!isPdf || file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new AppException("BKG_CONTRACT_INVALID_FILE_TYPE",
                    "Only PDF files up to 10MB are accepted", HttpStatus.BAD_REQUEST);
        }

        // Cho phép đính scan khi đã sẵn sàng ký, hoặc shell/DRAFT/PENDING_REVIEW (bỏ bước duyệt TM).
        if (contract.getStatus() != ContractStatus.APPROVED_FOR_SIGNING
                && contract.getStatus() != ContractStatus.DRAFT
                && contract.getStatus() != ContractStatus.PENDING_REVIEW) {
            throw new AppException("BKG_CONTRACT_NOT_APPROVED_FOR_SIGNING",
                    "Signed file can only be attached before the contract is already signed",
                    HttpStatus.CONFLICT);
        }

        DocumentMetadata metadata = contractStorageService.uploadSignedContract(file);
        contract.setSignedDocumentId(metadata.getId());
        contract.setStatus(ContractStatus.SIGNED);
        // New upload invalidates previous confirmation until Sales re-confirms.
        contract.setAmountsConfirmedAt(null);
        contract.setAmountsConfirmedBy(null);
        contract.setConfirmedTotalAmount(null);
        contract.setConfirmedDepositAmount(null);
        contract.setConfirmedCurrency(null);
        contract.setRevenueRecognizedAt(null);

        return toResponse(contractRepository.save(contract));
    }

    @Override
    @Transactional
    public ContractResponse extractAmounts(UUID contractId, UUID actorProfileId, Set<String> actorRoles,
            UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);
        assertCanAccessContract(contract, actorProfileId, actorRoles);
        if (contract.getSignedDocumentId() == null) {
            throw new AppException("BKG_CONTRACT_NOT_SIGNED",
                    "Attach signed PDF before extracting amounts", HttpStatus.CONFLICT);
        }
        BookingVersion version = contract.getBookingVersion();
        byte[] pdf = contractStorageService.download(contract.getSignedDocumentId());
        ContractAmountOcrService.ExtractionResult result = contractAmountOcrService.extract(
                pdf,
                version != null ? totalValue(version) : null,
                version != null ? version.getDepositAmount() : null);
        contract.setOcrTotalAmount(result.totalAmount());
        contract.setOcrDepositAmount(result.depositAmount());
        contract.setOcrCurrency(result.currency());
        contract.setOcrConfidence(result.confidence());
        contract.setOcrRawJson(result.rawJson());
        contract.setOcrExtractedAt(Instant.now());
        return toResponse(contractRepository.save(contract));
    }

    @Override
    @Transactional
    public ContractResponse confirmAmounts(UUID contractId, ConfirmContractAmountsRequest request,
            UUID salesProfileId, UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);
        if (contract.getStatus() != ContractStatus.SIGNED || contract.getSignedDocumentId() == null) {
            throw new AppException("BKG_CONTRACT_NOT_SIGNED",
                    "Confirm amounts only after signed PDF is attached", HttpStatus.CONFLICT);
        }
        if (contract.getRevenueRecognizedAt() != null) {
            throw new AppException("BKG_CONTRACT_REVENUE_LOCKED",
                    "Revenue already recognized — amounts cannot be changed", HttpStatus.CONFLICT);
        }
        contract.setConfirmedTotalAmount(request.confirmedTotalAmount());
        contract.setConfirmedDepositAmount(
                request.confirmedDepositAmount() != null ? request.confirmedDepositAmount() : BigDecimal.ZERO);
        contract.setConfirmedCurrency(
                StringUtils.hasText(request.currency()) ? request.currency().trim().toUpperCase() : "VND");
        contract.setAmountsConfirmedAt(Instant.now());
        contract.setAmountsConfirmedBy(actorAccountId);
        return toResponse(contractRepository.save(contract));
    }

    /**
     * Hoàn tất hợp đồng đã ký. Kênh OFFLINE + booking còn PROPOSAL_SENT: bản ký chính là sự chấp
     * nhận của trường (contract-as-acceptance, ADR-ALT-02) → version ACCEPTED (CONTRACT_SIGNED)
     * + 2 transition PROPOSAL_ACCEPTED rồi TOUR_CONFIRMED. Kênh ONLINE: ACCEPTED → CONFIRMED.
     * Duyệt nội dung hợp đồng dùng {@code contracts.status}, không còn trạng thái booking CONTRACT_*.
     */
    @Override
    @Transactional
    public ContractResponse finalizeSignedContract(UUID contractId, UUID salesProfileId, UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);

        if (contract.getStatus() != ContractStatus.SIGNED || contract.getSignedDocumentId() == null) {
            throw new AppException("BKG_CONTRACT_NOT_SIGNED",
                    "Contract must have the signed scan attached before finalizing", HttpStatus.CONFLICT);
        }
        if (contract.getAmountsConfirmedAt() == null || contract.getConfirmedTotalAmount() == null) {
            throw new AppException("BKG_CONTRACT_AMOUNTS_REQUIRED",
                    "Xác nhận tổng giá trị hợp đồng trước khi hoàn tất", HttpStatus.CONFLICT);
        }

        BookingVersion version = contract.getBookingVersion();
        Booking booking = version.getBooking();

        // Idempotent: lần finalize trước đã commit booking CONFIRMED (kể cả khi notification after-commit lỗi).
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            if (booking.getChannel() == BookingChannel.OFFLINE && booking.getStatus() == BookingStatus.PROPOSAL_SENT) {
                version.setStatus(BookingVersionStatus.ACCEPTED);
                version.setDecisionSource(ProposalDecisionSource.CONTRACT_SIGNED);
                version.setDecidedAt(Instant.now());
                bookingVersionRepository.save(version);
                bookingStateMachine.transition(booking, BookingTransitionEvent.PROPOSAL_ACCEPTED,
                        Set.of("SALES_STAFF"), actorAccountId, null);
            }

            bookingStateMachine.transition(booking, BookingTransitionEvent.TOUR_CONFIRMED,
                    Set.of("SALES_STAFF"), actorAccountId, null);
            bookingRepository.save(booking);
        }

        // Bàn giao lập kế hoạch vận hành (BR-30) — idempotent.
        operationPlanService.ensureForConfirmedBooking(booking.getId(), version.getId());

        if (contract.getRevenueRecognizedAt() == null) {
            contract.setRevenueRecognizedAt(Instant.now());
            contractRepository.save(contract);
        }

        return toResponse(contract);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ContractRevenueItemResponse> listRecognizedRevenue() {
        return contractRepository.findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc().stream()
                .filter(c -> c.getConfirmedTotalAmount() != null)
                .map(this::toRevenueItem)
                .toList();
    }

    private ContractRevenueItemResponse toRevenueItem(Contract contract) {
        BookingVersion version = contract.getBookingVersion();
        Booking booking = version != null ? version.getBooking() : null;
        Map<String, String> vars = displayVariables(version,
                contract.getVariables() == null ? Map.of() : contract.getVariables());
        return new ContractRevenueItemResponse(
                contract.getId(),
                booking != null ? booking.getId() : null,
                blankToNull(vars.get("ten_truong")),
                blankToNull(vars.get("ngay_tham_quan")),
                contract.getConfirmedTotalAmount(),
                contract.getConfirmedDepositAmount(),
                contract.getConfirmedCurrency() != null ? contract.getConfirmedCurrency() : "VND",
                contract.getRevenueRecognizedAt(),
                contract.getAmountsConfirmedAt());
    }

    /**
     * Sale sửa câu chữ điều khoản khi còn DRAFT — thay tải-Word-sửa-tay-upload-lại (ADR-ALT-03 mở
     * rộng). Chỉ ghi đè clause {@code editable=true} và CHỈ khi nội dung sale gửi lên thật sự khác
     * bản đã resolve hiện tại (tránh việc gọi lại API với nguyên văn cũ tự nhiên bị coi là "lệch
     * mẫu"). Một khi đã sửa, clause đó thoát khỏi placeholder — render sau này giữ nguyên chữ sale
     * gõ (so khớp lệch mẫu → luôn cần TM duyệt, đúng tinh thần ADR-ALT-02: đã tùy biến thì phải qua
     * người duyệt).
     */
    @Override
    @Transactional
    public ContractResponse updateClauses(UUID contractId, UpdateContractClausesRequest request,
            UUID salesProfileId, UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);
        Booking booking = contract.getBookingVersion() != null ? contract.getBookingVersion().getBooking() : null;
        if (booking == null || salesProfileId == null || !salesProfileId.equals(booking.getSalesStaffProfileId())) {
            throw new AppException("BKG_ACCESS_DENIED", "You do not have access to this contract", HttpStatus.FORBIDDEN);
        }
        if (contract.getStatus() != ContractStatus.DRAFT) {
            throw new AppException("BKG_CONTRACT_NOT_DRAFT",
                    "Contract clauses can only be edited while DRAFT", HttpStatus.CONFLICT);
        }
        List<ContractClauseSnapshot> clauses = contract.getClauses();
        List<String> bodies = request.getClauseBodies();
        if (clauses == null || bodies == null || clauses.size() != bodies.size()) {
            throw new AppException("BKG_CONTRACT_CLAUSE_MISMATCH",
                    "Clause list does not match the contract's current clauses", HttpStatus.BAD_REQUEST);
        }
        Map<String, String> variables = contract.getVariables() == null ? Map.of() : contract.getVariables();
        for (int i = 0; i < clauses.size(); i++) {
            ContractClauseSnapshot clause = clauses.get(i);
            String submitted = bodies.get(i);
            String currentRendered = ContractTemplateService.resolvePlaceholders(clause.getBody(), variables);
            if (submitted == null || normalize(submitted).equals(normalize(currentRendered))) {
                continue;
            }
            if (!clause.isEditable()) {
                throw new AppException("BKG_CONTRACT_CLAUSE_NOT_EDITABLE",
                        "Clause \"" + clause.getHeading() + "\" is not editable", HttpStatus.BAD_REQUEST);
            }
            clause.setBody(submitted);
        }
        contract.setClauses(clauses);
        contract.setContent(contractTemplateService.renderPlainText(clauses, variables));
        return toResponse(contractRepository.save(contract));
    }

    @Override
    @Transactional
    public ContractResponse regenerateFromActiveTemplate(UUID contractId, UUID actorProfileId, Set<String> actorRoles,
            UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);
        assertCanAccessContract(contract, actorProfileId, actorRoles);
        if (contract.getStatus() != ContractStatus.DRAFT) {
            throw new AppException("BKG_CONTRACT_TEMPLATE_REGENERATE_NOT_DRAFT",
                    "Only a DRAFT contract can be regenerated from the active template", HttpStatus.CONFLICT);
        }
        if (contract.getSignedDocumentId() != null) {
            throw new AppException("BKG_CONTRACT_TEMPLATE_REGENERATE_SIGNED_FILE_EXISTS",
                    "A contract with an attached signed file cannot be regenerated", HttpStatus.CONFLICT);
        }

        ContractTemplate template = contractTemplateService.getActiveTemplateOrThrow();
        Map<String, String> variables = contractTemplateService.resolveVariables(contract.getBookingVersion());
        contract.setContractTemplate(template);
        contract.setTemplateVersion(template.getVersion());
        contract.setClauses(contractTemplateService.snapshotClauses(template));
        contract.setVariables(variables);
        contract.setContent(template.getContent() != null && !template.getContent().isBlank()
                ? contractTemplateService.renderHtml(template.getContent(), variables)
                : contractTemplateService.renderPlainText(contract.getClauses(), variables));
        return toResponse(contractRepository.save(contract));
    }

    /**
     * @Transactional required: toResponse() traverses contract.getBookingVersion().getBooking() —
     * a lazy proxy two levels deep — which needs an open Hibernate session (Mockito unit tests
     * never catch this; see LazyInitializationException incident 2026-07-05).
     */
    @Override
    @Transactional(readOnly = true)
    public ContractResponse findById(UUID contractId, UUID actorProfileId, Set<String> actorRoles) {
        Contract contract = getOrThrow(contractId);
        assertCanAccessContract(contract, actorProfileId, actorRoles);
        return toResponse(contract);
    }

    @Override
    @Transactional(readOnly = true)
    public ContractResponse findActiveByBookingVersion(UUID bookingVersionId, UUID actorProfileId,
            Set<String> actorRoles) {
        return contractRepository.findByBookingVersion_Id(bookingVersionId).stream()
                .filter(c -> c.getStatus() != ContractStatus.REJECTED)
                .findFirst()
                .map(c -> {
                    assertCanAccessContract(c, actorProfileId, actorRoles);
                    return toResponse(c);
                })
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportDocx(UUID contractId) {
        return contractExportService.renderDocx(getOrThrow(contractId));
    }

    private Contract getOrThrow(UUID contractId) {
        return contractRepository.findById(contractId)
                .orElseThrow(() -> new AppException("BKG_CONTRACT_NOT_FOUND", "Contract not found", HttpStatus.NOT_FOUND));
    }

    private void assertCanAccessContract(Contract contract, UUID actorProfileId, Set<String> actorRoles) {
        // Operator cần xem lại điều khoản/giá trị hợp đồng khi vận hành chuyến — không scoped theo
        // "sở hữu" như Sales/School-rep vì operator không tạo/nắm booking, chỉ tự nhận Operation
        // Plan (xem 1 hợp đồng cụ thể, read-only) (2026-07-24).
        if (actorRoles.contains("TOUR_MANAGER") || actorRoles.contains("ADMIN")
                || actorRoles.contains("TOUR_OPERATOR_STAFF")) {
            return;
        }

        Booking booking = contract.getBookingVersion() != null ? contract.getBookingVersion().getBooking() : null;
        if (booking == null) {
            throw new AppException("BKG_ACCESS_DENIED", "You do not have access to this contract",
                    HttpStatus.FORBIDDEN);
        }

        boolean owns = false;
        if (actorRoles.contains("SALES_STAFF")) {
            owns = actorProfileId != null && actorProfileId.equals(booking.getSalesStaffProfileId());
        } else if (actorRoles.contains("SCHOOL_REPRESENTATIVE")) {
            owns = actorProfileId != null
                    && (actorProfileId.equals(booking.getSchoolRepresentativeProfileId())
                            || isSameSchool(actorProfileId, booking.getSchoolId()));
        }

        if (!owns) {
            throw new AppException("BKG_ACCESS_DENIED", "You do not have access to this contract",
                    HttpStatus.FORBIDDEN);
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

    private BigDecimal totalValue(BookingVersion version) {
        BigDecimal price = version.getPricePerStudent() != null ? version.getPricePerStudent() : BigDecimal.ZERO;
        return price.multiply(BigDecimal.valueOf(version.getNumberOfStudents()));
    }

    /**
     * Diff điều khoản với template gốc (ADR-ALT-03 §4): so sánh equality (normalize whitespace)
     * từng clause body — body còn nguyên placeholder nên merge dữ liệu KHÔNG tính là lệch.
     * Hợp đồng không có clause snapshot (tự soạn/legacy) → coi là lệch toàn bộ (index -1).
     */
    private List<Integer> computeDeviatedIndexes(Contract contract) {
        List<Integer> deviated = new ArrayList<>();
        List<ContractClauseSnapshot> clauses = contract.getClauses();
        if (clauses == null || contract.getContractTemplate() == null) {
            deviated.add(-1);
            return deviated;
        }
        List<ContractTemplateClause> templateClauses =
                contractTemplateService.getClauses(contract.getContractTemplate().getId());
        if (clauses.size() != templateClauses.size()) {
            deviated.add(-1);
        }
        for (int i = 0; i < clauses.size(); i++) {
            if (i >= templateClauses.size()
                    || !normalize(clauses.get(i).getBody()).equals(normalize(templateClauses.get(i).getBody()))) {
                deviated.add(i);
            }
        }
        return deviated;
    }

    private static String normalize(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }

    private ContractResponse toResponse(Contract contract) {
        BookingVersion version = contract.getBookingVersion();
        Booking booking = version != null ? version.getBooking() : null;
        UUID bookingVersionId = version != null ? version.getId() : null;
        UUID bookingId = booking != null ? booking.getId() : null;
        String signedFileUrl = contract.getSignedDocumentId() != null
                ? contractStorageService.generatePresignedGetUrl(contract.getSignedDocumentId())
                : null;
        // Chỉ tính diff khi có clause snapshot — màn TM highlight điều khoản lệch.
        List<Integer> deviated = contract.getClauses() != null && contract.getContractTemplate() != null
                ? computeDeviatedIndexes(contract)
                : List.of();
        Map<String, String> storedVars = contract.getVariables() == null ? Map.of() : contract.getVariables();
        // Shell upload-only không snapshot template/variables — resolve từ đề xuất để UI (drawer) có
        // tên trường / lịch trình / ngày khởi hành.
        Map<String, String> displayVars = displayVariables(version, storedVars);
        List<ContractClauseSnapshot> renderedClauses = contract.getClauses() == null ? null : contract.getClauses()
                .stream()
                .map(clause -> new ContractClauseSnapshot(
                        clause.getSortOrder(),
                        clause.getHeading(),
                        ContractTemplateService.resolvePlaceholders(clause.getBody(), displayVars),
                        clause.isEditable(),
                        clause.isRequired()))
                .toList();
        return new ContractResponse(
                contract.getId(),
                bookingVersionId,
                bookingId,
                blankToNull(displayVars.get("ten_truong")),
                blankToNull(displayVars.get("danh_sach_hoat_dong")),
                blankToNull(displayVars.get("ngay_tham_quan")),
                version != null ? version.getNumberOfStudents() : 0,
                version != null ? totalValue(version) : BigDecimal.ZERO,
                version != null ? version.getDepositAmount() : null,
                contract.getStatus(),
                contract.getContent(),
                contract.getTemplateVersion(),
                renderedClauses,
                deviated,
                contract.getSignedDocumentId(),
                signedFileUrl,
                contract.getRejectionReason(),
                contract.getSubmittedAt(),
                contract.getReviewedAt(),
                contract.getCreatedAt(),
                contract.getUpdatedAt(),
                contract.getOcrTotalAmount(),
                contract.getOcrDepositAmount(),
                contract.getOcrCurrency(),
                contract.getOcrConfidence(),
                contract.getOcrExtractedAt(),
                contract.getConfirmedTotalAmount(),
                contract.getConfirmedDepositAmount(),
                contract.getConfirmedCurrency(),
                contract.getAmountsConfirmedAt(),
                contract.getRevenueRecognizedAt());
    }

    /** Ưu tiên biến đã lưu trên contract; thiếu thì suy từ booking version (đường upload-only). */
    private Map<String, String> displayVariables(BookingVersion version, Map<String, String> storedVars) {
        boolean missingDisplay = isBlank(storedVars.get("ten_truong"))
                || isBlank(storedVars.get("danh_sach_hoat_dong"))
                || isBlank(storedVars.get("ngay_tham_quan"));
        if (version == null || !missingDisplay) {
            return storedVars;
        }
        Map<String, String> resolved = new java.util.HashMap<>(contractTemplateService.resolveVariables(version));
        storedVars.forEach((key, value) -> {
            if (!isBlank(value)) {
                resolved.put(key, value);
            }
        });
        return resolved;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToNull(String value) {
        return isBlank(value) ? null : value;
    }
}
