package com.ventourkids.features.parent.dto;

public record LinkChildDetailsRequest(
        String guardianName,
        String relationship,
        String phone,
        String note
) {
}
