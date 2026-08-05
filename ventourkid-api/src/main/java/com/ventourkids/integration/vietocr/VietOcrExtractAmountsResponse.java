package com.ventourkids.integration.vietocr;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record VietOcrExtractAmountsResponse(
        String engine,
        String mode,
        BigDecimal totalAmount,
        BigDecimal depositAmount,
        String currency,
        BigDecimal confidence,
        String rawText,
        Integer pageCount,
        Map<String, Object> proposalHints,
        List<String> parseNotes) {
}
