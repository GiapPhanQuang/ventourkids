package com.ventourkids.features.identity.schoolregistration.dto;

import org.springframework.web.multipart.MultipartFile;

public record SubmitRegistrationCommand(
        String schoolName,
        String schoolAddress,
        String schoolPhone,
        String schoolEmail,
        String schoolWebsite,
        String repFullName,
        String repPositionTitle,
        String repDepartment,
        String repEmail,
        String repPhone,
        String loginPassword,
        MultipartFile proofDocument
) {}
