package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.dto.ContractResponse;
import com.ventourkids.features.booking.entity.ContractStatus;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

public interface ContractService {
    /** Tour Manager queue — used by PendingContractsPage (status=SUBMITTED). */
    List<ContractResponse> findByStatus(ContractStatus status);

    /** BR-61 (external storage), ADR-04 §4 (single active contract per version). */
    ContractResponse upload(UUID bookingVersionId, MultipartFile file, UUID contractTemplateId, UUID salesProfileId,
            UUID actorAccountId);

    /** BR-11 — requires a signed file to already be uploaded. */
    ContractResponse submit(UUID contractId, UUID salesProfileId, UUID actorAccountId);

    /** BR-12 — Tour Manager only. */
    ContractResponse approve(UUID contractId, UUID tourManagerProfileId, UUID actorAccountId);

    /** BR-12 — Tour Manager only. */
    ContractResponse reject(UUID contractId, String reason, UUID tourManagerProfileId, UUID actorAccountId);

    ContractResponse findById(UUID contractId, UUID actorProfileId, java.util.Set<String> actorRoles);
}
