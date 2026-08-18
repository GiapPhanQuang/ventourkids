package com.ventourkids.features.roster.service;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Normalizes class names so equivalent user-entered labels map to one database key.
 */
@Component
public class ClassNameNormalizer {
    /**
     * Normalizes a class name for lookup.
     *
     * @param className raw class name
     * @return uppercase normalized class key
     */
    public String normalize(String className) {
        if (className == null) {
            return "";
        }
        String value = Normalizer.normalize(className.trim(), Normalizer.Form.NFKC);
        value = value.replaceAll("\\s+", "");
        return value.replace("–", "-").replace("—", "-").toLowerCase(Locale.ROOT);
    }

    /**
     * Extracts the grade (Khối) from the class name (e.g., "10A1" -> "10", "Lớp 3B" -> "3").
     */
    public String extractGrade(String className) {
        if (className == null || className.isBlank()) {
            return null;
        }
        String value = Normalizer.normalize(className.trim(), Normalizer.Form.NFKC);
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(?:[lL]ớp\\s*)?(\\d+)").matcher(value);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }
}
