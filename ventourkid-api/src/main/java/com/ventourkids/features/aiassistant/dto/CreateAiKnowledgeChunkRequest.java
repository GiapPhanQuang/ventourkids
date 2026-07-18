package com.ventourkids.features.aiassistant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateAiKnowledgeChunkRequest(
        @Size(max = 64) String chunkKey,
        @NotBlank @Size(max = 120) String section,
        @NotEmpty List<@NotBlank @Size(max = 32) String> audience,
        @NotBlank String question,
        @NotBlank String answer,
        boolean enabled,
        boolean placeholder,
        int sortOrder
) {
}
