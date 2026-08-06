package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.ContractResponse;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContractServiceImplTest {

    private static final UUID BOOKING_VERSION_ID = UUID.randomUUID();
    private static final UUID CONTRACT_ID = UUID.randomUUID();
    private static final UUID SALES_STAFF_PROFILE_ID = UUID.randomUUID();
    private static final UUID TOUR_MANAGER_PROFILE_ID = UUID.randomUUID();
    private static final UUID ACTOR_ACCOUNT_ID = UUID.randomUUID();
    private static final UUID DOCUMENT_ID = UUID.randomUUID();
    private static final UUID TEMPLATE_ID = UUID.randomUUID();
    private static final BigDecimal REVIEW_THRESHOLD = BigDecimal.valueOf(100_000_000);

    @Mock
    private BookingVersionRepository bookingVersionRepository;
    @Mock
    private ContractRepository contractRepository;
    @Mock
    private ContractTemplateRepository contractTemplateRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private ContractStorageService contractStorageService;
    @Mock
    private BookingStateMachine bookingStateMachine;
    @Mock
    private OperationPlanService operationPlanService;
    @Mock
    private ContractTemplateService contractTemplateService;
    @Mock
    private ContractExportService contractExportService;
    @Mock
    private SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;

    private ContractService contractService;

    @BeforeEach
    void setUp() {
        contractService = new ContractServiceImpl(bookingVersionRepository, contractRepository,
                contractTemplateRepository, bookingRepository, contractStorageService, bookingStateMachine,
                operationPlanService, contractTemplateService, contractExportService, schoolRepresentativeProfileRepository,
                Mockito.mock(ContractAmountOcrService.class),
                REVIEW_THRESHOLD);
    }

    private Booking bookingWithStatus(BookingStatus status) {
        Booking booking = new Booking();
        booking.setId(UUID.randomUUID());
        booking.setStatus(status);
        booking.setSalesStaffProfileId(SALES_STAFF_PROFILE_ID);
        return booking;
    }

    private Contract contractWithStatus(ContractStatus status) {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setStatus(status);
        contract.setBookingVersion(versionOf(bookingWithStatus(BookingStatus.ACCEPTED)));
        return contract;
    }

    private BookingVersion versionOf(Booking booking) {
        BookingVersion version = new BookingVersion();
        version.setId(BOOKING_VERSION_ID);
        version.setBooking(booking);
        version.setStatus(BookingVersionStatus.SENT);
        return version;
    }

    private ContractTemplate templateV1() {
        ContractTemplate template = new ContractTemplate();
        template.setId(TEMPLATE_ID);
        template.setName("Mặc định");
        template.setVersion(1);
        return template;
    }

    private ContractTemplateClause templateClause(ContractTemplate template) {
        ContractTemplateClause clause = new ContractTemplateClause();
        clause.setTemplate(template);
        clause.setSortOrder(0);
        clause.setHeading("NỘI DUNG CHUYẾN THAM QUAN");
        clause.setBody("Số học sinh: {{so_hoc_sinh}}");
        clause.setRequired(true);
        return clause;
    }

    /** Contract DRAFT snapshot y nguyên template (khớp chuẩn). */
    private Contract draftMatchingTemplate(BookingVersion version) {
        ContractTemplate template = templateV1();
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setBookingVersion(version);
        contract.setStatus(ContractStatus.DRAFT);
        contract.setContractTemplate(template);
        contract.setTemplateVersion(1);
        contract.setClauses(List.of(new ContractClauseSnapshot(0, "NỘI DUNG CHUYẾN THAM QUAN",
                "Số học sinh: {{so_hoc_sinh}}", false, true)));
        contract.setVariables(Map.of("so_hoc_sinh", "80"));
        lenient().when(contractTemplateService.getClauses(TEMPLATE_ID))
                .thenReturn(List.of(templateClause(template)));
        return contract;
    }

    private MultipartFile pdfFile() {
        return new MockMultipartFile("file", "hop-dong.pdf", "application/pdf", new byte[] { 1, 2, 3 });
    }

    // === createDraft() ===
    @Test
    void createDraft_whenActiveContractExists_shouldThrow() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        when(bookingVersionRepository.findById(BOOKING_VERSION_ID)).thenReturn(Optional.of(version));
        when(contractRepository.existsByBookingVersion_IdAndStatusIn(any(), any())).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> contractService.createDraft(BOOKING_VERSION_ID,
                null, null, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_ALREADY_ACTIVE");
        verify(contractRepository, never()).save(any());
    }

    @Test
    void createDraft_withExplicitContent_shouldCreateCustomContractWithoutClauses() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        when(bookingVersionRepository.findById(BOOKING_VERSION_ID)).thenReturn(Optional.of(version));
        when(contractRepository.existsByBookingVersion_IdAndStatusIn(any(), any())).thenReturn(false);
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.createDraft(BOOKING_VERSION_ID, null, "Nội dung tuỳ chỉnh",
                SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ContractStatus.DRAFT);
        assertThat(response.content()).isEqualTo("Nội dung tuỳ chỉnh");
        assertThat(response.clauses()).isNull(); // tự soạn — không snapshot → submitReview sẽ bắt buộc duyệt
    }

    /** Đường chuẩn: không content / template → shell sẵn upload bản ký. */
    @Test
    void createDraft_withoutContent_shouldCreateUploadReadyShell() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        when(bookingVersionRepository.findById(BOOKING_VERSION_ID)).thenReturn(Optional.of(version));
        when(contractRepository.existsByBookingVersion_IdAndStatusIn(any(), any())).thenReturn(false);
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.createDraft(BOOKING_VERSION_ID, null, null,
                SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ContractStatus.APPROVED_FOR_SIGNING);
        assertThat(response.clauses()).isNull();
        assertThat(response.templateVersion()).isNull();
        verify(contractTemplateService, never()).getActiveTemplateOrThrow();
    }

    /** Legacy — sinh từ template khi truyền contractTemplateId tường minh. */
    @Test
    void createDraft_withTemplateId_shouldSnapshotTemplateAndResolveVariables() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        ContractTemplate template = templateV1();
        List<ContractClauseSnapshot> snapshot = List.of(new ContractClauseSnapshot(0, "NỘI DUNG CHUYẾN THAM QUAN",
                "Số học sinh: {{so_hoc_sinh}}", false, true));
        when(bookingVersionRepository.findById(BOOKING_VERSION_ID)).thenReturn(Optional.of(version));
        when(contractRepository.existsByBookingVersion_IdAndStatusIn(any(), any())).thenReturn(false);
        when(contractTemplateRepository.findById(TEMPLATE_ID)).thenReturn(Optional.of(template));
        when(contractTemplateService.snapshotClauses(template)).thenReturn(snapshot);
        when(contractTemplateService.resolveVariables(version)).thenReturn(Map.of("so_hoc_sinh", "80"));
        when(contractTemplateService.renderPlainText(snapshot, Map.of("so_hoc_sinh", "80")))
                .thenReturn("HỢP ĐỒNG... Số học sinh: 80");
        when(contractTemplateService.getClauses(TEMPLATE_ID)).thenReturn(List.of(templateClause(template)));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.createDraft(BOOKING_VERSION_ID, TEMPLATE_ID, null,
                SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ContractStatus.DRAFT);
        assertThat(response.templateVersion()).isEqualTo(1);
        assertThat(response.clauses()).hasSize(1);
        assertThat(response.content()).contains("80");
        assertThat(response.deviatedClauseIndexes()).isEmpty();
    }

    // === submitReview() — routing có điều kiện (UT-ALT-CTR-01..04) ===
    @Test
    void submitReview_matchingTemplateUnderThresholdOnline_shouldAutoApprove() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED); // channel mặc định ONLINE
        BookingVersion version = versionOf(booking);
        version.setNumberOfStudents(80);
        version.setPricePerStudent(new BigDecimal("850000")); // 68tr < ngưỡng 100tr
        Contract contract = draftMatchingTemplate(version);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.submitReview(CONTRACT_ID, SALES_STAFF_PROFILE_ID,
                ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ContractStatus.APPROVED_FOR_SIGNING);
        assertThat(response.submittedAt()).isNotNull();
    }

    @Test
    void submitReview_withEditedClause_shouldRequireReview() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        Contract contract = draftMatchingTemplate(version);
        contract.getClauses().get(0).setBody("Điều khoản đã bị sale sửa tay");
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.submitReview(CONTRACT_ID, SALES_STAFF_PROFILE_ID,
                ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ContractStatus.PENDING_REVIEW);
        assertThat(response.deviatedClauseIndexes()).contains(0);
    }

    @Test
    void submitReview_offlineChannel_shouldAlwaysRequireReview() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        booking.setChannel(BookingChannel.OFFLINE);
        BookingVersion version = versionOf(booking);
        Contract contract = draftMatchingTemplate(version); // khớp template vẫn phải duyệt vì OFFLINE
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.submitReview(CONTRACT_ID, SALES_STAFF_PROFILE_ID,
                ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ContractStatus.PENDING_REVIEW);
    }

    @Test
    void submitReview_overValueThreshold_shouldRequireReview() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        version.setNumberOfStudents(200);
        version.setPricePerStudent(new BigDecimal("850000")); // 170tr > ngưỡng 100tr
        Contract contract = draftMatchingTemplate(version);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.submitReview(CONTRACT_ID, SALES_STAFF_PROFILE_ID,
                ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ContractStatus.PENDING_REVIEW);
    }

    @Test
    void submitReview_whenNotDraft_shouldThrow() {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setStatus(ContractStatus.SIGNED);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));

        AppException ex = assertThrows(AppException.class, () ->
                contractService.submitReview(CONTRACT_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_NOT_DRAFT");
    }

    // === attachSignedFile() — cho phép DRAFT / PENDING_REVIEW / APPROVED_FOR_SIGNING ===
    @Test
    void attachSignedFile_withNonPdfFile_shouldThrowInvalidFileType() {
        Contract contract = contractWithStatus(ContractStatus.APPROVED_FOR_SIGNING);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));

        MultipartFile docx = new MockMultipartFile("file", "hop-dong.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", new byte[] { 1 });

        AppException ex = assertThrows(AppException.class, () ->
                contractService.attachSignedFile(CONTRACT_ID, docx, SALES_STAFF_PROFILE_ID, Set.of("SALES_STAFF"),
                        ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_INVALID_FILE_TYPE");
        verify(contractStorageService, never()).uploadSignedContract(any());
    }

    @Test
    void attachSignedFile_whenDraft_shouldStoreFileAndBecomeSigned() {
        Contract contract = contractWithStatus(ContractStatus.DRAFT);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(DOCUMENT_ID);
        when(contractStorageService.uploadSignedContract(any())).thenReturn(metadata);
        when(contractStorageService.generatePresignedGetUrl(DOCUMENT_ID)).thenReturn("https://s3/presigned");
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.attachSignedFile(CONTRACT_ID, pdfFile(), SALES_STAFF_PROFILE_ID,
                Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID);

        assertThat(response.signedDocumentId()).isEqualTo(DOCUMENT_ID);
        assertThat(response.status()).isEqualTo(ContractStatus.SIGNED);
    }

    @Test
    void attachSignedFile_whenAlreadySigned_shouldThrow() {
        Contract contract = contractWithStatus(ContractStatus.SIGNED);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));

        AppException ex = assertThrows(AppException.class, () ->
                contractService.attachSignedFile(CONTRACT_ID, pdfFile(), SALES_STAFF_PROFILE_ID, Set.of("SALES_STAFF"),
                        ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_NOT_APPROVED_FOR_SIGNING");
        verify(contractStorageService, never()).uploadSignedContract(any());
    }

    @Test
    void attachSignedFile_whenApprovedForSigning_shouldStoreFileAndBecomeSigned() {
        Contract contract = contractWithStatus(ContractStatus.APPROVED_FOR_SIGNING);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(DOCUMENT_ID);
        when(contractStorageService.uploadSignedContract(any())).thenReturn(metadata);
        when(contractStorageService.generatePresignedGetUrl(DOCUMENT_ID)).thenReturn("https://s3/presigned");
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.attachSignedFile(CONTRACT_ID, pdfFile(), SALES_STAFF_PROFILE_ID,
                Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID);

        assertThat(response.signedDocumentId()).isEqualTo(DOCUMENT_ID);
        assertThat(response.status()).isEqualTo(ContractStatus.SIGNED);
    }

    private void withConfirmedAmounts(Contract contract) {
        contract.setConfirmedTotalAmount(BigDecimal.valueOf(15_000_000));
        contract.setConfirmedDepositAmount(BigDecimal.valueOf(4_500_000));
        contract.setConfirmedCurrency("VND");
        contract.setAmountsConfirmedAt(java.time.Instant.now());
        contract.setAmountsConfirmedBy(ACTOR_ACCOUNT_ID);
    }

    // === finalizeSignedContract() — UT-ALT-CTR-09/10/11 ===
    /** Kênh OFFLINE: bản ký = trường chấp nhận → PROPOSAL_ACCEPTED rồi TOUR_CONFIRMED (2 history). */
    @Test
    void finalize_offlineChannel_shouldAcceptProposalThenConfirm() {
        Booking booking = bookingWithStatus(BookingStatus.PROPOSAL_SENT);
        booking.setChannel(BookingChannel.OFFLINE);
        BookingVersion version = versionOf(booking);
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setBookingVersion(version);
        contract.setStatus(ContractStatus.SIGNED);
        contract.setSignedDocumentId(DOCUMENT_ID);
        withConfirmedAmounts(contract);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(contractStorageService.generatePresignedGetUrl(DOCUMENT_ID)).thenReturn("https://s3/presigned");
        when(bookingVersionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        contractService.finalizeSignedContract(CONTRACT_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(version.getStatus()).isEqualTo(BookingVersionStatus.ACCEPTED);
        assertThat(version.getDecisionSource()).isEqualTo(ProposalDecisionSource.CONTRACT_SIGNED);
        assertThat(contract.getRevenueRecognizedAt()).isNotNull();
        InOrder inOrder = Mockito.inOrder(bookingStateMachine);
        inOrder.verify(bookingStateMachine).transition(booking, BookingTransitionEvent.PROPOSAL_ACCEPTED,
                Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID, null);
        inOrder.verify(bookingStateMachine).transition(booking, BookingTransitionEvent.TOUR_CONFIRMED,
                Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID, null);
        verify(operationPlanService).ensureForConfirmedBooking(booking.getId(), BOOKING_VERSION_ID);
    }

    /** Kênh ONLINE: giữ hành vi 1 transition (regression). */
    @Test
    void finalize_onlineChannel_shouldOnlyConfirm() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED); // ONLINE mặc định
        BookingVersion version = versionOf(booking);
        version.setStatus(BookingVersionStatus.ACCEPTED);
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setBookingVersion(version);
        contract.setStatus(ContractStatus.SIGNED);
        contract.setSignedDocumentId(DOCUMENT_ID);
        withConfirmedAmounts(contract);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(contractStorageService.generatePresignedGetUrl(DOCUMENT_ID)).thenReturn("https://s3/presigned");
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        contractService.finalizeSignedContract(CONTRACT_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.TOUR_CONFIRMED,
                Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID, null);
        verify(bookingStateMachine, never()).transition(any(), org.mockito.ArgumentMatchers.eq(
                BookingTransitionEvent.PROPOSAL_ACCEPTED), any(), any(), any());
        assertThat(version.getDecisionSource()).isNull();
        verify(operationPlanService).ensureForConfirmedBooking(booking.getId(), BOOKING_VERSION_ID);
    }

    @Test
    void finalize_whenNotSigned_shouldThrow() {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setStatus(ContractStatus.APPROVED_FOR_SIGNING);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));

        AppException ex = assertThrows(AppException.class, () ->
                contractService.finalizeSignedContract(CONTRACT_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_NOT_SIGNED");
        verify(operationPlanService, never()).ensureForConfirmedBooking(any(), any());
    }

    @Test
    void finalize_whenAmountsNotConfirmed_shouldThrow() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setBookingVersion(versionOf(booking));
        contract.setStatus(ContractStatus.SIGNED);
        contract.setSignedDocumentId(DOCUMENT_ID);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));

        AppException ex = assertThrows(AppException.class, () ->
                contractService.finalizeSignedContract(CONTRACT_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_AMOUNTS_REQUIRED");
    }

    /** Retry sau khi booking đã CONFIRMED (vd. notification after-commit lỗi nhưng TX chính ok). */
    @Test
    void finalize_whenBookingAlreadyConfirmed_shouldBeIdempotent() {
        Booking booking = bookingWithStatus(BookingStatus.CONFIRMED);
        BookingVersion version = versionOf(booking);
        version.setStatus(BookingVersionStatus.ACCEPTED);
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setBookingVersion(version);
        contract.setStatus(ContractStatus.SIGNED);
        contract.setSignedDocumentId(DOCUMENT_ID);
        withConfirmedAmounts(contract);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(contractStorageService.generatePresignedGetUrl(DOCUMENT_ID)).thenReturn("https://s3/presigned");

        contractService.finalizeSignedContract(CONTRACT_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        verify(bookingStateMachine, never()).transition(any(), any(), any(), any(), any());
        verify(operationPlanService).ensureForConfirmedBooking(booking.getId(), BOOKING_VERSION_ID);
        assertThat(contract.getRevenueRecognizedAt()).isNotNull();
    }

    // === approve()/reject() — duyệt NỘI DUNG trước ký (UT-ALT-CTR-05/06) ===
    @Test
    void approve_whenPendingReview_shouldBecomeApprovedForSigning() {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setStatus(ContractStatus.PENDING_REVIEW);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.approve(CONTRACT_ID, TOUR_MANAGER_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ContractStatus.APPROVED_FOR_SIGNING);
        assertThat(contract.getReviewedByTourManagerProfileId()).isEqualTo(TOUR_MANAGER_PROFILE_ID);
        // Duyệt nội dung trước ký KHÔNG chuyển trạng thái booking.
        verify(bookingStateMachine, never()).transition(any(), any(), any(), any(), any());
    }

    @Test
    void reject_whenPendingReview_shouldReturnToDraftWithReason() {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setStatus(ContractStatus.PENDING_REVIEW);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.reject(CONTRACT_ID, "Giá lệch chính sách",
                TOUR_MANAGER_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ContractStatus.DRAFT);
        assertThat(response.rejectionReason()).isEqualTo("Giá lệch chính sách");
        verify(bookingStateMachine, never()).transition(any(), any(), any(), any(), any());
    }

    @Test
    void approve_whenNotPendingReview_shouldThrow() {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setStatus(ContractStatus.DRAFT);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));

        AppException ex = assertThrows(AppException.class, () ->
                contractService.approve(CONTRACT_ID, TOUR_MANAGER_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_NOT_PENDING_REVIEW");
    }

    // === findActiveByBookingVersion() ===
    @Test
    void findActiveByBookingVersion_shouldSkipRejectedAndReturnActive() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        Contract rejected = new Contract();
        rejected.setId(UUID.randomUUID());
        rejected.setBookingVersion(version);
        rejected.setStatus(ContractStatus.REJECTED);
        Contract active = new Contract();
        active.setId(CONTRACT_ID);
        active.setBookingVersion(version);
        active.setStatus(ContractStatus.DRAFT);
        when(contractRepository.findByBookingVersion_Id(BOOKING_VERSION_ID))
                .thenReturn(List.of(rejected, active));

        ContractResponse response = contractService.findActiveByBookingVersion(BOOKING_VERSION_ID,
                SALES_STAFF_PROFILE_ID, Set.of("SALES_STAFF"));

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(CONTRACT_ID);
    }

    @Test
    void findActiveByBookingVersion_whenNoContract_shouldReturnNull() {
        when(contractRepository.findByBookingVersion_Id(BOOKING_VERSION_ID)).thenReturn(List.of());

        assertThat(contractService.findActiveByBookingVersion(BOOKING_VERSION_ID, SALES_STAFF_PROFILE_ID,
                Set.of("SALES_STAFF"))).isNull();
    }

    // Operator xem lại hợp đồng khi vận hành chuyến — read-only, không scoped theo "sở hữu"
    // booking (operator không tạo/nắm booking) (2026-07-24).
    @Test
    void findActiveByBookingVersion_whenTourOperatorStaff_returnsContractUnconditionally() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        Contract active = new Contract();
        active.setId(CONTRACT_ID);
        active.setBookingVersion(version);
        active.setStatus(ContractStatus.DRAFT);
        when(contractRepository.findByBookingVersion_Id(BOOKING_VERSION_ID)).thenReturn(List.of(active));

        ContractResponse response = contractService.findActiveByBookingVersion(BOOKING_VERSION_ID,
                UUID.randomUUID(), Set.of("TOUR_OPERATOR_STAFF"));

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(CONTRACT_ID);
    }

    @Test
    void findActiveByBookingVersion_whenUnrelatedRole_throwsAccessDenied() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        Contract active = new Contract();
        active.setId(CONTRACT_ID);
        active.setBookingVersion(version);
        active.setStatus(ContractStatus.DRAFT);
        when(contractRepository.findByBookingVersion_Id(BOOKING_VERSION_ID)).thenReturn(List.of(active));

        AppException ex = assertThrows(AppException.class, () -> contractService.findActiveByBookingVersion(
                BOOKING_VERSION_ID, UUID.randomUUID(), Set.of("PARENT")));

        assertThat(ex.getCode()).isEqualTo("BKG_ACCESS_DENIED");
    }
}
