package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.ContractResponse;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.entity.ContractTemplate;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.booking.repository.ContractTemplateRepository;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.management.operationplan.service.OperationPlanService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ContractServiceImpl implements ContractService {

    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024; // 10MB, BR-61 / UploadContract.tsx prototype
    private static final List<ContractStatus> ACTIVE_STATUSES =
            List.of(ContractStatus.DRAFT, ContractStatus.SUBMITTED, ContractStatus.APPROVED);

    private final BookingVersionRepository bookingVersionRepository;
    private final ContractRepository contractRepository;
    private final ContractTemplateRepository contractTemplateRepository;
    private final BookingRepository bookingRepository;
    private final ContractStorageService contractStorageService;
    private final BookingStateMachine bookingStateMachine;
    private final OperationPlanService operationPlanService;

    public ContractServiceImpl(BookingVersionRepository bookingVersionRepository,
            ContractRepository contractRepository,
            ContractTemplateRepository contractTemplateRepository,
            BookingRepository bookingRepository,
            ContractStorageService contractStorageService,
            BookingStateMachine bookingStateMachine,
            OperationPlanService operationPlanService) {
        this.bookingVersionRepository = bookingVersionRepository;
        this.contractRepository = contractRepository;
        this.contractTemplateRepository = contractTemplateRepository;
        this.bookingRepository = bookingRepository;
        this.contractStorageService = contractStorageService;
        this.operationPlanService = operationPlanService;
        this.bookingStateMachine = bookingStateMachine;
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
        contract.setStatus(ContractStatus.DRAFT);

        if (contractTemplateId != null) {
            ContractTemplate template = contractTemplateRepository.findById(contractTemplateId)
                    .orElseThrow(() -> new AppException("BKG_TEMPLATE_NOT_FOUND", "Contract template not found",
                            HttpStatus.NOT_FOUND));
            contract.setContractTemplate(template);
            contract.setContent(template.getContent());
        } else if (content != null && !content.isBlank()) {
            contract.setContent(content);
        } else {
            contract.setContent(generateContentFromBooking(version));
        }

        return toResponse(contractRepository.save(contract));
    }

    /** Default contract text when Sales Staff supplies neither a template nor custom content — a sample
     * Vietnamese excursion-service contract filled in from the accepted proposal's data, for the Sales
     * Staff to export to Word, sign with the school, scan and attach (see attachSignedFile()). */
    private String generateContentFromBooking(BookingVersion version) {
        Booking booking = version.getBooking();
        BigDecimal pricePerStudent = version.getPricePerStudent() != null ? version.getPricePerStudent() : BigDecimal.ZERO;
        BigDecimal totalValue = pricePerStudent.multiply(BigDecimal.valueOf(version.getNumberOfStudents()));
        BigDecimal depositPercent = version.getDepositPercent() != null ? version.getDepositPercent() : BigDecimal.ZERO;
        BigDecimal depositAmount = version.getDepositAmount() != null ? version.getDepositAmount() : BigDecimal.ZERO;
        String vehicleType = version.getVehicleType() != null ? version.getVehicleType() : "chưa xác định";
        String otherInfo = version.getOtherInfo() != null && !version.getOtherInfo().isBlank()
                ? version.getOtherInfo() : "Không có.";

        return """
                CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM
                Độc lập - Tự do - Hạnh phúc
                --------------------

                HỢP ĐỒNG DỊCH VỤ TỔ CHỨC CHUYẾN THAM QUAN
                Số: ......../HĐDV-VTK

                Hôm nay, ngày ...... tháng ...... năm ............, tại ................................, chúng tôi gồm:

                BÊN A (BÊN SỬ DỤNG DỊCH VỤ) - NHÀ TRƯỜNG
                - Đơn vị: ..................................................................
                - Đại diện: ..............................  Chức vụ: ..............................
                - Địa chỉ: ................................................................
                - Điện thoại: ..............................

                BÊN B (BÊN CUNG CẤP DỊCH VỤ)
                - Đơn vị: CÔNG TY VENTOURKIDS
                - Đại diện: ..............................  Chức vụ: ..............................
                - Địa chỉ: ................................................................
                - Điện thoại: ..............................

                Hai bên thống nhất ký kết hợp đồng với các điều khoản sau:

                ĐIỀU 1. NỘI DUNG CHUYẾN THAM QUAN
                - Khối lớp tham gia: %s
                - Số học sinh dự kiến: %d
                - Số hướng dẫn viên: %d
                - Số thiết bị theo dõi (tracker): %d
                - Phương tiện: %d xe (%s)
                - Ngày dự kiến: %s
                - Lịch trình/hoạt động chi tiết: theo phụ lục đính kèm đề xuất đã được nhà trường chấp nhận.

                ĐIỀU 2. GIÁ TRỊ HỢP ĐỒNG VÀ PHƯƠNG THỨC THANH TOÁN
                - Đơn giá: %s VNĐ/học sinh.
                - Tổng giá trị hợp đồng (dự kiến): %s VNĐ (%d học sinh × đơn giá).
                - Đặt cọc: %s%% tổng giá trị = %s VNĐ, thanh toán khi ký hợp đồng.
                - Phần còn lại thanh toán trước ngày khởi hành theo thỏa thuận hai bên.

                ĐIỀU 3. TRÁCH NHIỆM CỦA BÊN B
                - Tổ chức chuyến tham quan an toàn, đúng lịch trình đã thống nhất.
                - Bố trí đầy đủ hướng dẫn viên, phương tiện và thiết bị theo dõi.
                - Mua bảo hiểm cho học sinh trong suốt hành trình.

                ĐIỀU 4. TRÁCH NHIỆM CỦA BÊN A
                - Cung cấp danh sách học sinh và thông tin cần thiết đúng thời hạn.
                - Thanh toán đầy đủ, đúng hạn theo Điều 2.
                - Phối hợp quản lý học sinh trong suốt chuyến đi.

                ĐIỀU 5. ĐIỀU KHOẢN KHÁC
                %s

                ĐIỀU 6. HIỆU LỰC HỢP ĐỒNG
                Hợp đồng có hiệu lực kể từ ngày ký, được lập thành 02 bản có giá trị pháp lý như nhau,
                mỗi bên giữ 01 bản.

                        ĐẠI DIỆN BÊN A                                  ĐẠI DIỆN BÊN B
                     (Ký, ghi rõ họ tên)                            (Ký, ghi rõ họ tên)
                """.formatted(
                booking.getTargetGrade() != null ? booking.getTargetGrade() : "................",
                version.getNumberOfStudents(),
                version.getNumberOfTourGuides(),
                version.getNumberOfTrackers(),
                version.getNumberOfVehicles(),
                vehicleType,
                booking.getDesiredTourDate() != null ? booking.getDesiredTourDate().toString() : "................",
                formatMoney(pricePerStudent),
                formatMoney(totalValue),
                version.getNumberOfStudents(),
                depositPercent.stripTrailingZeros().toPlainString(),
                formatMoney(depositAmount),
                otherInfo);
    }

    /** Vietnamese-grouped money (e.g. 20.400.000) for the sample contract text. */
    private String formatMoney(BigDecimal value) {
        return java.text.NumberFormat.getInstance(new java.util.Locale("vi", "VN")).format(value);
    }

    @Override
    @Transactional
    public ContractResponse attachSignedFile(UUID contractId, MultipartFile file, UUID salesProfileId,
            UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);

        // BR-61 / UploadContract.tsx prototype constraint
        boolean isPdf = "application/pdf".equals(file.getContentType());
        if (!isPdf || file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new AppException("BKG_CONTRACT_INVALID_FILE_TYPE",
                    "Only PDF files up to 10MB are accepted", HttpStatus.BAD_REQUEST);
        }

        if (contract.getStatus() != ContractStatus.DRAFT) {
            throw new AppException("BKG_CONTRACT_NOT_DRAFT",
                    "Signed file can only be attached while the contract is DRAFT", HttpStatus.CONFLICT);
        }

        DocumentMetadata metadata = contractStorageService.uploadSignedContract(file);
        contract.setSignedDocumentId(metadata.getId());

        return toResponse(contractRepository.save(contract));
    }

    @Override
    @Transactional
    public ContractResponse submit(UUID contractId, UUID salesProfileId, UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);

        // BR-11
        if (contract.getSignedDocumentId() == null) {
            throw new AppException("BKG_CONTRACT_MISSING_FILE",
                    "Signed contract file is required before submission", HttpStatus.BAD_REQUEST);
        }

        contract.setStatus(ContractStatus.SUBMITTED);
        contract.setSubmittedAt(Instant.now());
        Contract saved = contractRepository.save(contract);

        Booking booking = contract.getBookingVersion().getBooking();
        bookingStateMachine.transition(booking, BookingTransitionEvent.CONTRACT_UPLOADED,
                Set.of("SALES_STAFF"), actorAccountId, null);
        bookingRepository.save(booking);

        return toResponse(saved);
    }

    @Override
    @Transactional
    public ContractResponse finalizeSignedContract(UUID contractId, UUID salesProfileId, UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);

        // BR-11 — signed scan must be attached first.
        if (contract.getSignedDocumentId() == null) {
            throw new AppException("BKG_CONTRACT_MISSING_FILE",
                    "Signed contract file is required before finalizing", HttpStatus.BAD_REQUEST);
        }

        // TEMPORARY skip of Tour Manager approval: auto-approve the contract.
        contract.setStatus(ContractStatus.APPROVED);
        contract.setReviewedAt(Instant.now());
        Contract saved = contractRepository.save(contract);

        // Booking ACCEPTED → CONFIRMED (dedicated SALES_STAFF skip rule in BookingStateMachineImpl).
        Booking booking = contract.getBookingVersion().getBooking();
        bookingStateMachine.transition(booking, BookingTransitionEvent.TOUR_CONFIRMED,
                Set.of("SALES_STAFF"), actorAccountId, null);
        bookingRepository.save(booking);

        // Hand off to operation planning (BR-30 — plan only for a CONFIRMED booking).
        operationPlanService.createForConfirmedBooking(booking.getId(), contract.getBookingVersion().getId());

        return toResponse(saved);
    }

    @Override
    @Transactional
    public ContractResponse approve(UUID contractId, UUID tourManagerProfileId, UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);

        contract.setStatus(ContractStatus.APPROVED); // BR-12
        contract.setReviewedByTourManagerProfileId(tourManagerProfileId);
        contract.setReviewedAt(Instant.now());
        Contract saved = contractRepository.save(contract);

        Booking booking = contract.getBookingVersion().getBooking();
        bookingStateMachine.transition(booking, BookingTransitionEvent.CONTRACT_APPROVED,
                Set.of("TOUR_MANAGER"), actorAccountId, null);
        bookingRepository.save(booking);

        return toResponse(saved);
    }

    @Override
    @Transactional
    public ContractResponse reject(UUID contractId, String reason, UUID tourManagerProfileId, UUID actorAccountId) {
        Contract contract = getOrThrow(contractId);

        contract.setStatus(ContractStatus.REJECTED); // BR-12
        contract.setRejectionReason(reason);
        contract.setReviewedByTourManagerProfileId(tourManagerProfileId);
        contract.setReviewedAt(Instant.now());
        Contract saved = contractRepository.save(contract);

        Booking booking = contract.getBookingVersion().getBooking();
        bookingStateMachine.transition(booking, BookingTransitionEvent.CONTRACT_REJECTED,
                Set.of("TOUR_MANAGER"), actorAccountId, reason);
        bookingRepository.save(booking);

        return toResponse(saved);
    }

    /**
     * @Transactional required: toResponse() traverses contract.getBookingVersion().getBooking() —
     * a lazy proxy two levels deep, not just an id lookup — which needs an open Hibernate session
     * to initialize. Without it, this throws LazyInitializationException in production (Mockito
     * unit tests never catch this — mocks don't reproduce real proxy/session semantics).
     */
    @Override
    @Transactional(readOnly = true)
    public ContractResponse findById(UUID contractId, UUID actorProfileId, Set<String> actorRoles) {
        Contract contract = getOrThrow(contractId);
        return toResponse(contract);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ContractResponse> findByStatus(ContractStatus status) {
        return contractRepository.findByStatus(status).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ContractResponse findActiveByBookingVersion(UUID bookingVersionId) {
        return contractRepository.findByBookingVersion_Id(bookingVersionId).stream()
                .filter(c -> c.getStatus() != ContractStatus.REJECTED)
                .findFirst()
                .map(this::toResponse)
                .orElse(null);
    }

    private Contract getOrThrow(UUID contractId) {
        return contractRepository.findById(contractId)
                .orElseThrow(() -> new AppException("BKG_CONTRACT_NOT_FOUND", "Contract not found", HttpStatus.NOT_FOUND));
    }

    private ContractResponse toResponse(Contract contract) {
        UUID bookingVersionId = contract.getBookingVersion() != null ? contract.getBookingVersion().getId() : null;
        UUID bookingId = contract.getBookingVersion() != null && contract.getBookingVersion().getBooking() != null
                ? contract.getBookingVersion().getBooking().getId() : null;
        // Presigned URL is generated fresh on every read, never persisted — it expires after 15
        // minutes (see AwsS3ContractStorageService), so a stored URL would go stale.
        String signedFileUrl = contract.getSignedDocumentId() != null
                ? contractStorageService.generatePresignedGetUrl(contract.getSignedDocumentId())
                : null;
        return new ContractResponse(
                contract.getId(),
                bookingVersionId,
                bookingId,
                contract.getStatus(),
                contract.getContent(),
                contract.getSignedDocumentId(),
                signedFileUrl,
                contract.getRejectionReason(),
                contract.getSubmittedAt(),
                contract.getReviewedAt(),
                contract.getCreatedAt(),
                contract.getUpdatedAt());
    }
}
