package com.ventourkids.management.blog.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ventourkids.management.blog.entity.BlogMediaType;
import com.ventourkids.management.blog.entity.BlogMediaUsage;

import java.time.Instant;
import java.util.UUID;

/**
 * One entry in {@code system_policies.value_jsonb} for code {@code MEDIA_LIBRARY} (category {@code BLOG}).
 */
public record BlogMediaAssetJson(
        @JsonProperty("id") UUID id,
        @JsonProperty("document_metadata_id") UUID documentMetadataId,
        @JsonProperty("uploaded_by") UUID uploadedBy,
        @JsonProperty("media_type") BlogMediaType mediaType,
        @JsonProperty("usage") BlogMediaUsage usage,
        @JsonProperty("created_at") Instant createdAt
) {
}
