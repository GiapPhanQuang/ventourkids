package com.ventourkids.features.aiassistant.tool;

import java.util.Map;

public record AiDataToolResult(
        String toolCode,
        Map<String, Object> facts,
        String factsSummary
) {
}
