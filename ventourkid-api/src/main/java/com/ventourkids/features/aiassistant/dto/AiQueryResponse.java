package com.ventourkids.features.aiassistant.dto;

import java.util.List;

/**
 * Response body for the AI query endpoint (UC-AI-03 source boundary).
 */
public record AiQueryResponse(
        String answer,
        boolean grounded,
        String sourceDisclaimer,
        List<AiSourceItem> sources,
        List<AiSuggestedTour> suggestedTours
) {
    public AiQueryResponse {
        sources = sources == null ? List.of() : List.copyOf(sources);
        suggestedTours = suggestedTours == null ? List.of() : List.copyOf(suggestedTours);
    }

    public AiQueryResponse(String answer, boolean grounded, String sourceDisclaimer, List<AiSourceItem> sources) {
        this(answer, grounded, sourceDisclaimer, sources, List.of());
    }
}
