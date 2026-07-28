package com.ventourkids.features.schoolregistration.dto;

import java.util.UUID;

public record PublicSchoolSearchResponse(
        UUID id,
        String name,
        String addressLine,
        String phone,
        String email,
        String websiteUrl,
        Double latitude,
        Double longitude
) {}
