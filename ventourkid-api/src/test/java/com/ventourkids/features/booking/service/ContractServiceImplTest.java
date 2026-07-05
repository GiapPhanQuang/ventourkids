package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.ContractResponse;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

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

    @Mock
    private BookingVersionRepository bookingVersionRepository;
    @Mock
    private ContractRepository contractRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private ContractStorageService contractStorageService;
    @Mock
    private BookingStateMachine bookingStateMachine;

    private ContractService contractService;

    @BeforeEach
    void setUp() {
        contractService = new ContractServiceImpl(bookingVersionRepository, contractRepository, bookingRepository,
                contractStorageService, bookingStateMachine);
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

    // === upload() — ADR-04 §4 ===
    @Test
    void upload_whenActiveContractExists_shouldThrow() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        when(bookingVersionRepository.findById(BOOKING_VERSION_ID)).thenReturn(Optional.of(version));
        when(contractRepository.existsByBookingVersion_IdAndStatusIn(BOOKING_VERSION_ID,
                List.of(ContractStatus.DRAFT, ContractStatus.SUBMITTED, ContractStatus.APPROVED)))
                .thenReturn(true);

        AppException ex = assertThrows(AppException.class, () ->
                contractService.upload(BOOKING_VERSION_ID, pdfFile(), null, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_ALREADY_ACTIVE");
        verify(contractRepository, never()).save(any());
    }

    @Test
    void upload_withNonPdfFile_shouldThrowInvalidFileType() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        when(bookingVersionRepository.findById(BOOKING_VERSION_ID)).thenReturn(Optional.of(version));
        when(contractRepository.existsByBookingVersion_IdAndStatusIn(any(), any())).thenReturn(false);

        MultipartFile docx = new MockMultipartFile("file", "hop-dong.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", new byte[] {1});

        AppException ex = assertThrows(AppException.class, () ->
                contractService.upload(BOOKING_VERSION_ID, docx, null, SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("BKG_CONTRACT_INVALID_FILE_TYPE");
        verify(contractStorageService, never()).uploadSignedContract(any());
    }

    @Test
    void upload_withValidPdf_shouldCreateDraftContract() {
        Booking booking = bookingWithStatus(BookingStatus.ACCEPTED);
        BookingVersion version = versionOf(booking);
        when(bookingVersionRepository.findById(BOOKING_VERSION_ID)).thenReturn(Optional.of(version));
        when(contractRepository.existsByBookingVersion_IdAndStatusIn(any(), any())).thenReturn(false);
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(DOCUMENT_ID);
        when(contractStorageService.uploadSignedContract(any())).thenReturn(metadata);
        when(contractRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ContractResponse response = contractService.upload(BOOKING_VERSION_ID, pdfFile(), null,
                SALES_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ContractStatus.DRAFT);
        assertThat(response.signedDocumentId()).isEqualTo(DOCUMENT_ID);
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
