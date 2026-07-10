package com.ventourkids.features.aiassistant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record AiStreamMessageRequest(
        @NotNull UUID conversationId,
        @NotBlank @Size(max = 500) String question
) {
}
