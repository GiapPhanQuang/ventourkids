package com.ventourkids.features.schoolregistration.service;

import com.ventourkids.features.schoolregistration.dto.RegistrationRequestFilterDto;
import com.ventourkids.features.schoolregistration.dto.SchoolRepRegistrationDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface AdminSchoolRepresentativeApprovalService {
    Page<SchoolRepRegistrationDto> getRegistrations(RegistrationRequestFilterDto filter, Pageable pageable);
    String getProofDocumentPresignedUrl(UUID requestId);
    void approveRegistration(UUID requestId, UUID adminId);
    void requestRevision(UUID requestId, UUID adminId, String reviewerNotes);
    void rejectRegistration(UUID requestId, UUID adminId, String reason);
}
