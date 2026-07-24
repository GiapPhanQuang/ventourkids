package com.ventourkids.management.tourcatalog.dto;

import java.util.UUID;

public record TourPackageImageResponse(
        UUID id,
        UUID documentMetadataId,
        String url,
        String caption,
        int sortOrder,
        boolean isCover) {
}
