package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.dto.ContractResponse;
import com.ventourkids.features.booking.entity.ContractStatus;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

public interface ContractService {
    /** Tour Manager queue — used by PendingContractsPage (status=SUBMITTED). */
    List<ContractResponse> findByStatus(ContractStatus status);

    /**
     * Creates a Contract DRAFT with no signed file yet (ADR-04 §4 single-active-contract rule
     * still applies). Content resolves from, in order: an explicit contractTemplateId, explicit
     * content text, or an auto-generated summary of the booking's accepted proposal — the Sales
     * Staff prints this to sign with the school, then attaches the scan via attachSignedFile().
     */
    ContractResponse createDraft(UUID bookingVersionId, UUID contractTemplateId, String content, UUID salesProfileId,
            UUID actorAccountId);

    /**
     * Attaches (or replaces) the signed scan on an existing DRAFT contract — BR-61 (external
     * storage). Callable repeatedly while still DRAFT, e.g. to redo a bad scan.
     */
    ContractResponse attachSignedFile(UUID contractId, MultipartFile file, UUID salesProfileId, UUID actorAccountId);

    /** BR-11 — requires a signed file to already be uploaded. */
    ContractResponse submit(UUID contractId, UUID salesProfileId, UUID actorAccountId);

    /**
     * TEMPORARY (2026-07-06): skips Tour Manager approval. After the signed file is attached, the
     * Sales Staff finalizes — contract → APPROVED, booking → CONFIRMED, and an OperationPlan stub is
     * created for the confirmed booking (BR-30). Manager review will be re-introduced later.
     */
    ContractResponse finalizeSignedContract(UUID contractId, UUID salesProfileId, UUID actorAccountId);

    /** BR-12 — Tour Manager only. */
    ContractResponse approve(UUID contractId, UUID tourManagerProfileId, UUID actorAccountId);

    /** BR-12 — Tour Manager only. */
    ContractResponse reject(UUID contractId, String reason, UUID tourManagerProfileId, UUID actorAccountId);

    ContractResponse findById(UUID contractId, UUID actorProfileId, java.util.Set<String> actorRoles);

    /**
     * The active (non-REJECTED) contract for a booking version, or null if none exists yet.
     * Used by the Sales/School-Rep booking detail "Contract" tab so it can show the actual
     * contract state instead of a status-guessed placeholder.
     */
    ContractResponse findActiveByBookingVersion(UUID bookingVersionId);
}
