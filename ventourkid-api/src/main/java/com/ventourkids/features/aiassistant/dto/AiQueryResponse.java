package com.ventourkids.features.aiassistant.dto;

import java.util.List;

/**
 * Response body for the AI query endpoint (UC-AI-03 source boundary).
 */
public record AiQueryResponse(
        String answer,
        boolean grounded,
        String sourceDisclaimer,
        List<AiSourceItem> sources
) {
}
