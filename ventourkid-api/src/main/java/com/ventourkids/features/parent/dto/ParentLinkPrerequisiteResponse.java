package com.ventourkids.features.parent.dto;

public record ParentLinkPrerequisiteResponse(
        boolean hasParentProfile,
        boolean hasPhoneNumber,
        String message
) {
}
