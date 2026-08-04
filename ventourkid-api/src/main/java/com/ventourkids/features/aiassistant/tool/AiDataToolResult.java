package com.ventourkids.features.aiassistant.tool;

import java.util.Map;

/**
 * Structured data-tool output.
 *
 * <p>When {@code formattedAnswer} is present, the query pipeline should return it as-is
 * (skip LLM paraphrase) so list formatting cannot be mangled by the model.</p>
 */
public record AiDataToolResult(
        String toolCode,
        Map<String, Object> facts,
        String factsSummary,
        String formattedAnswer
) {
    public AiDataToolResult(String toolCode, Map<String, Object> facts, String factsSummary) {
        this(toolCode, facts, factsSummary, null);
    }

    public boolean hasFormattedAnswer() {
        return formattedAnswer != null && !formattedAnswer.isBlank();
    }
}
