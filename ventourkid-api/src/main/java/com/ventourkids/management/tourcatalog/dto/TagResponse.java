package com.ventourkids.management.tourcatalog.dto;

import java.util.UUID;

/**
 * Tag payload for the frontend chip picker (KTBMS-TOURPACKAGE-EDS-002 §4.2 Tab "Thẻ").
 */
public record TagResponse(
        UUID id,
        String name,
        String description) {
}
