package com.ventourkids.features.aiassistant.tool;

import java.text.Normalizer;
import java.util.Locale;

final class AiQuestionNormalizer {
    private AiQuestionNormalizer() {
    }

    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            return "";
        }
        String withoutDiacritics = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return withoutDiacritics
                .replace('đ', 'd')
                .replaceAll("\\s+", " ")
                .trim();
    }
}
