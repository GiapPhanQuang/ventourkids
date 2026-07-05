package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.dto.ContractResponse;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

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
    private final BookingRepository bookingRepository;
    private final ContractStorageService contractStorageService;
    private final BookingStateMachine bookingStateMachine;

    public ContractServiceImpl(BookingVersionRepository bookingVersionRepository,
            ContractRepository contractRepository,
            BookingRepository bookingRepository,
            ContractStorageService contractStorageService,
            BookingStateMachine bookingStateMachine) {
        this.bookingVersionRepository = bookingVersionRepository;
        this.contractRepository = contractRepository;
        this.bookingRepository = bookingRepository;
        this.contractStorageService = contractStorageService;
        this.bookingStateMachine = bookingStateMachine;
    }

    @Override
    @Transactional
    public ContractResponse upload(UUID bookingVersionId, MultipartFile file, UUID contractTemplateId,
            UUID salesProfileId, UUID actorAccountId) {
        BookingVersion version = bookingVersionRepository.findById(bookingVersionId)
                .orElseThrow(() -> new AppException("BKG_VERSION_NOT_FOUND", "Booking version not found",
                        HttpStatus.NOT_FOUND));

        // ADR-04 §4
        if (contractRepository.existsByBookingVersion_IdAndStatusIn(bookingVersionId, ACTIVE_STATUSES)) {
            throw new AppException("BKG_CONTRACT_ALREADY_ACTIVE",
                    "An active contract already exists for this booking version", HttpStatus.CONFLICT);
        }

        // BR-61 / UploadContract.tsx prototype constraint
        boolean isPdf = "application/pdf".equals(file.getContentType());
        if (!isPdf || file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new AppException("BKG_CONTRACT_INVALID_FILE_TYPE",
                    "Only PDF files up to 10MB are accepted", HttpStatus.BAD_REQUEST);
        }

        DocumentMetadata metadata = contractStorageService.uploadSignedContract(file);

        Contract contract = new Contract();
        contract.setBookingVersion(version);
        contract.setSignedDocumentId(metadata.getId());
        contract.setStatus(ContractStatus.DRAFT);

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

    @Override
    public ContractResponse findById(UUID contractId, UUID actorProfileId, Set<String> actorRoles) {
        Contract contract = getOrThrow(contractId);
        return toResponse(contract);
    }

    @Override
    public List<ContractResponse> findByStatus(ContractStatus status) {
        return contractRepository.findByStatus(status).stream().map(this::toResponse).toList();
    }

    private Contract getOrThrow(UUID contractId) {
        return contractRepository.findById(contractId)
                .orElseThrow(() -> new AppException("BKG_CONTRACT_NOT_FOUND", "Contract not found", HttpStatus.NOT_FOUND));
    }

    private ContractResponse toResponse(Contract contract) {
        UUID bookingVersionId = contract.getBookingVersion() != null ? contract.getBookingVersion().getId() : null;
        UUID bookingId = contract.getBookingVersion() != null && contract.getBookingVersion().getBooking() != null
                ? contract.getBookingVersion().getBooking().getId() : null;
        return new ContractResponse(
                contract.getId(),
                bookingVersionId,
                bookingId,
                contract.getStatus(),
                contract.getSignedDocumentId(),
                contract.getRejectionReason(),
                contract.getSubmittedAt(),
                contract.getReviewedAt(),
                contract.getCreatedAt(),
                contract.getUpdatedAt());
    }
}
