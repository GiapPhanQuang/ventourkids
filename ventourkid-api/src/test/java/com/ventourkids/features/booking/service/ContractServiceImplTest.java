package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.ContractResponse;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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

    private ContractService contractService;

    @BeforeEach
    void setUp() {
        contractService = new ContractServiceImpl(bookingVersionRepository, contractRepository,
                contractTemplateRepository, bookingRepository, contractStorageService, bookingStateMachine,
                operationPlanService);
    }

    private BookingVersion versionOf(Booking booking) {
        BookingVersion version = new BookingVersion();
        version.setId(BOOKING_VERSION_ID);
        version.setBooking(booking);
        return version;
    }

    private Booking bookingWithStatus(BookingStatus status) {
        Booking booking = new Booking();
        booking.setId(UUID.randomUUID());
        booking.setStatus(status);
        return booking;
    }

    private MultipartFile pdfFile() {
        return new MockMultipartFile("file", "hop-dong.pdf", "application/pdf", new byte[] {1, 2, 3});
    }

    // === createDraft() — ADR-04 §4, no file required yet ===
    @Test
    void createDraft_whenActiveContractExists_shouldThrow() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        when(bookingVersionRepository.findById(BOOKING_VERSION_ID)).thenReturn(Optional.of(version));
        when(contractRepository.existsByBookingVersion_IdAndStatusIn(BOOKING_VERSION_ID,
                List.of(ContractStatus.DRAFT, ContractStatus.SUBMITTED, ContractStatus.APPROVED)))
                .thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> contractService.createDraft(BOOKING_VERSION_ID,
                null, null, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_ALREADY_ACTIVE");
        verify(contractRepository, never()).save(any());
    }

    @Test
    void createDraft_withExplicitContent_shouldUseItDirectlyAndRequireNoFile() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        when(bookingVersionRepository.findById(BOOKING_VERSION_ID)).thenReturn(Optional.of(version));
        when(contractRepository.existsByBookingVersion_IdAndStatusIn(any(), any())).thenReturn(false);
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.createDraft(BOOKING_VERSION_ID, null, "Nội dung tuỳ chỉnh",
                SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ContractStatus.DRAFT);
        assertThat(response.content()).isEqualTo("Nội dung tuỳ chỉnh");
        assertThat(response.signedDocumentId()).isNull();
        verify(contractStorageService, never()).uploadSignedContract(any());
    }

    @Test
    void createDraft_withoutContentOrTemplate_shouldAutoGenerateFromBookingAndVersion() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        booking.setTargetGrade("Khối 4");
        BookingVersion version = versionOf(booking);
        version.setNumberOfStudents(80);
        version.setPricePerStudent(BigDecimal.valueOf(850000));
        when(bookingVersionRepository.findById(BOOKING_VERSION_ID)).thenReturn(Optional.of(version));
        when(contractRepository.existsByBookingVersion_IdAndStatusIn(any(), any())).thenReturn(false);
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.createDraft(BOOKING_VERSION_ID, null, null,
                SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        // Money is rendered with Vietnamese grouping (850.000) in the sample contract template.
        assertThat(response.content()).contains("Khối 4").contains("80").contains("850.000");
    }

    @Test
    void createDraft_withContractTemplateId_shouldCopyTemplateContent() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        when(bookingVersionRepository.findById(BOOKING_VERSION_ID)).thenReturn(Optional.of(version));
        when(contractRepository.existsByBookingVersion_IdAndStatusIn(any(), any())).thenReturn(false);
        ContractTemplate template = new ContractTemplate();
        template.setId(TEMPLATE_ID);
        template.setContent("Mẫu hợp đồng chuẩn");
        when(contractTemplateRepository.findById(TEMPLATE_ID)).thenReturn(Optional.of(template));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.createDraft(BOOKING_VERSION_ID, TEMPLATE_ID, null,
                SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.content()).isEqualTo("Mẫu hợp đồng chuẩn");
    }

    // === attachSignedFile() — only while DRAFT, repeatable to redo a bad scan ===
    @Test
    void attachSignedFile_withNonPdfFile_shouldThrowInvalidFileType() {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setStatus(ContractStatus.DRAFT);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));

        MultipartFile docx = new MockMultipartFile("file", "hop-dong.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", new byte[] {1});

        AppException ex = assertThrows(AppException.class, () ->
                contractService.attachSignedFile(CONTRACT_ID, docx, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_INVALID_FILE_TYPE");
        verify(contractStorageService, never()).uploadSignedContract(any());
    }

    @Test
    void attachSignedFile_whenContractNotDraft_shouldThrow() {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setStatus(ContractStatus.SUBMITTED);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));

        AppException ex = assertThrows(AppException.class, () ->
                contractService.attachSignedFile(CONTRACT_ID, pdfFile(), SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_NOT_DRAFT");
        verify(contractStorageService, never()).uploadSignedContract(any());
    }

    @Test
    void attachSignedFile_onDraftContract_shouldSetSignedDocumentIdAndStayDraft() {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setStatus(ContractStatus.DRAFT);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(DOCUMENT_ID);
        when(contractStorageService.uploadSignedContract(any())).thenReturn(metadata);
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.attachSignedFile(CONTRACT_ID, pdfFile(), SALES_STAFF_PROFILE_ID,
                ACTOR_ACCOUNT_ID);

        assertThat(response.signedDocumentId()).isEqualTo(DOCUMENT_ID);
        assertThat(contract.getStatus()).isEqualTo(ContractStatus.DRAFT);
    }

    // === findActiveByBookingVersion() — Contract tab data ===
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

        ContractResponse response = contractService.findActiveByBookingVersion(BOOKING_VERSION_ID);

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(CONTRACT_ID);
    }

    @Test
    void findActiveByBookingVersion_whenNoContract_shouldReturnNull() {
        when(contractRepository.findByBookingVersion_Id(BOOKING_VERSION_ID)).thenReturn(List.of());

        assertThat(contractService.findActiveByBookingVersion(BOOKING_VERSION_ID)).isNull();
    }

    // === submit() — BR-11 ===
    @Test
    void submit_whenNoSignedDocument_shouldThrow() {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setStatus(ContractStatus.DRAFT);
        contract.setSignedDocumentId(null);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));

        AppException ex = assertThrows(AppException.class, () ->
                contractService.submit(CONTRACT_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_MISSING_FILE");
    }

    @Test
    void submit_whenSignedDocumentPresent_shouldSetSubmittedAndTransitionBooking() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setBookingVersion(version);
        contract.setStatus(ContractStatus.DRAFT);
        contract.setSignedDocumentId(DOCUMENT_ID);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        contractService.submit(CONTRACT_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(contract.getStatus()).isEqualTo(ContractStatus.SUBMITTED);
        assertThat(contract.getSubmittedAt()).isNotNull();
        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.CONTRACT_UPLOADED,
                Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID, null);
    }

    // === finalizeSignedContract() — TEMP skip TM approval + operation plan ===
    @Test
    void finalizeSignedContract_shouldApproveConfirmAndCreateOperationPlan() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setBookingVersion(version);
        contract.setStatus(ContractStatus.DRAFT);
        contract.setSignedDocumentId(DOCUMENT_ID);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        contractService.finalizeSignedContract(CONTRACT_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(contract.getStatus()).isEqualTo(ContractStatus.APPROVED);
        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.TOUR_CONFIRMED,
                Set.of("SALES_STAFF"), ACTOR_ACCOUNT_ID, null);
        verify(operationPlanService).createForConfirmedBooking(booking.getId(), BOOKING_VERSION_ID);
    }

    @Test
    void finalizeSignedContract_whenNoSignedFile_shouldThrow() {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setStatus(ContractStatus.DRAFT);
        contract.setSignedDocumentId(null);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));

        AppException ex = assertThrows(AppException.class, () ->
                contractService.finalizeSignedContract(CONTRACT_ID, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_MISSING_FILE");
        verify(operationPlanService, never()).createForConfirmedBooking(any(), any());
    }

    // === approve() — BR-12 ===
    @Test
    void approve_shouldSetApprovedAndTransitionBooking() {
        Booking booking = bookingWithStatus(BookingStatus.CONTRACT_UPLOADED);
        BookingVersion version = versionOf(booking);
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setBookingVersion(version);
        contract.setStatus(ContractStatus.SUBMITTED);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        contractService.approve(CONTRACT_ID, TOUR_MANAGER_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(contract.getStatus()).isEqualTo(ContractStatus.APPROVED);
        assertThat(contract.getReviewedByTourManagerProfileId()).isEqualTo(TOUR_MANAGER_PROFILE_ID);
        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.CONTRACT_APPROVED,
                Set.of("TOUR_MANAGER"), ACTOR_ACCOUNT_ID, null);
    }

    // === reject() — BR-12 ===
    @Test
    void reject_shouldSetRejectedWithReasonAndTransitionBookingBack() {
        Booking booking = bookingWithStatus(BookingStatus.CONTRACT_UPLOADED);
        BookingVersion version = versionOf(booking);
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setBookingVersion(version);
        contract.setStatus(ContractStatus.SUBMITTED);
        when(contractRepository.findById(CONTRACT_ID)).thenReturn(Optional.of(contract));
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(bookingRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        contractService.reject(CONTRACT_ID, "Thiếu chữ ký trang 2", TOUR_MANAGER_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(contract.getStatus()).isEqualTo(ContractStatus.REJECTED);
        assertThat(contract.getRejectionReason()).isEqualTo("Thiếu chữ ký trang 2");
        verify(bookingStateMachine).transition(booking, BookingTransitionEvent.CONTRACT_REJECTED,
                Set.of("TOUR_MANAGER"), ACTOR_ACCOUNT_ID, "Thiếu chữ ký trang 2");
    }
}
